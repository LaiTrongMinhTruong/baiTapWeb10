package vn.iotstar.baitapweb10.service;

import com.nimbusds.jwt.JWTClaimsSet;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.LockedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.iotstar.baitapweb10.dto.SessionResponse;
import vn.iotstar.baitapweb10.entity.RefreshToken;
import vn.iotstar.baitapweb10.entity.RevokeReason;
import vn.iotstar.baitapweb10.entity.RevokedAccessToken;
import vn.iotstar.baitapweb10.entity.User;
import vn.iotstar.baitapweb10.exception.ApiException;
import vn.iotstar.baitapweb10.exception.TokenExpiredException;
import vn.iotstar.baitapweb10.exception.TokenRevokedException;
import vn.iotstar.baitapweb10.repository.RefreshTokenRepository;
import vn.iotstar.baitapweb10.repository.RevokedAccessTokenRepository;
import vn.iotstar.baitapweb10.util.DeviceUtil;
import vn.iotstar.baitapweb10.util.HashUtil;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class TokenManagementService {

    private final RefreshTokenRepository refreshTokenRepository;
    private final RevokedAccessTokenRepository revokedAccessTokenRepository;
    private final JwtService jwtService;

    @Value("${security.jwt.refresh-expiration-time:604800000}")
    private long refreshExpirationMs;

    public record IssuedRefreshToken(String rawToken, RefreshToken entity) {
    }

    public record RotatedTokens(User user, String accessToken, long expiresIn, String rawRefreshToken) {
    }

    @Transactional
    public IssuedRefreshToken issueRefreshToken(User user, String ipAddress, String userAgent) {
        return createToken(user, UUID.randomUUID().toString(), ipAddress, userAgent);
    }

    @Transactional(noRollbackFor = {TokenRevokedException.class, TokenExpiredException.class, LockedException.class})
    public RotatedTokens rotateRefreshToken(String rawToken, String ipAddress, String userAgent) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new TokenRevokedException("Không tìm thấy refresh token. Vui lòng đăng nhập lại.");
        }

        String tokenHash = HashUtil.sha256Hex(rawToken);
        RefreshToken existing = refreshTokenRepository.findByTokenHashWithUser(tokenHash)
                .orElseThrow(() -> new TokenRevokedException("Refresh token không hợp lệ hoặc không tồn tại."));

        Instant now = Instant.now();

        if (existing.isRevoked()) {
            // Phát hiện tái sử dụng refresh token đã thu hồi -> thu hồi toàn bộ chuỗi (family)
            int affected = refreshTokenRepository.revokeAllActiveByFamilyId(
                    existing.getFamilyId(), now, RevokeReason.REUSE_DETECTED);
            log.warn("Refresh token reuse detected for userId={}, familyId={}, revoked {} active tokens",
                    existing.getUser().getId(), existing.getFamilyId(), affected);
            throw new TokenRevokedException(
                    "Phát hiện sử dụng lại refresh token đã thu hồi. Toàn bộ phiên liên quan đã bị đóng để bảo vệ tài khoản.");
        }

        if (existing.isExpired(now)) {
            throw new TokenExpiredException("Phiên đăng nhập (refresh token) đã hết hạn. Vui lòng đăng nhập lại.");
        }

        User user = existing.getUser();
        if (!user.isAccountNonLocked()) {
            refreshTokenRepository.revokeAllActiveByUserId(user.getId(), now, RevokeReason.ACCOUNT_LOCKED);
            throw new LockedException("Tài khoản của bạn đã bị khóa.");
        }

        IssuedRefreshToken replacement = createToken(user, existing.getFamilyId(), ipAddress, userAgent);
        existing.setRevokedAt(now);
        existing.setRevokedReason(RevokeReason.ROTATED);
        existing.setReplacedById(replacement.entity().getId());
        existing.setLastUsedAt(now);
        refreshTokenRepository.save(existing);

        String newAccessToken = jwtService.generateAccessToken(user);
        return new RotatedTokens(user, newAccessToken, jwtService.getExpirationTime(), replacement.rawToken());
    }

    @Transactional
    public void revokeByRawRefreshToken(String rawToken, RevokeReason reason) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        String tokenHash = HashUtil.sha256Hex(rawToken);
        Optional<RefreshToken> found = refreshTokenRepository.findByTokenHashWithUser(tokenHash);
        found.ifPresent(rt -> {
            if (!rt.isRevoked()) {
                rt.setRevokedAt(Instant.now());
                rt.setRevokedReason(reason);
                refreshTokenRepository.save(rt);
            }
        });
    }

    @Transactional
    public int revokeAllForUser(Long userId, RevokeReason reason) {
        return refreshTokenRepository.revokeAllActiveByUserId(userId, Instant.now(), reason);
    }

    @Transactional
    public void blacklistAccessToken(String rawAccessToken, User fallbackUser, String reason) {
        if (rawAccessToken == null || rawAccessToken.isBlank()) {
            return;
        }
        try {
            JWTClaimsSet claims = jwtService.parseAndValidate(rawAccessToken);
            String jti = claims.getJWTID();
            if (jti == null || revokedAccessTokenRepository.existsByJti(jti)) {
                return;
            }
            RevokedAccessToken entry = RevokedAccessToken.builder()
                    .jti(jti)
                    .user(fallbackUser)
                    .expiresAt(claims.getExpirationTime().toInstant())
                    .revokedAt(Instant.now())
                    .reason(reason)
                    .build();
            revokedAccessTokenRepository.save(entry);
        } catch (RuntimeException ignored) {
            // Access token đã hết hạn hoặc không hợp lệ -> không cần đưa vào blacklist
        }
    }

    @Transactional(readOnly = true)
    public List<SessionResponse> listActiveSessions(Long userId, String currentRawRefreshToken) {
        String currentHash = (currentRawRefreshToken != null && !currentRawRefreshToken.isBlank())
                ? HashUtil.sha256Hex(currentRawRefreshToken)
                : null;
        Instant now = Instant.now();
        return refreshTokenRepository.findActiveByUserId(userId, now).stream()
                .map(rt -> new SessionResponse(
                        rt.getId(),
                        rt.getDeviceLabel(),
                        rt.getIpAddress(),
                        rt.getIssuedAt(),
                        rt.getLastUsedAt(),
                        rt.getExpiresAt(),
                        currentHash != null && HashUtil.constantTimeEquals(rt.getTokenHash(), currentHash)
                ))
                .toList();
    }

    @Transactional
    public void revokeUserSession(Long userId, Long sessionId) {
        RefreshToken token = refreshTokenRepository.findById(sessionId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND",
                        "Không tìm thấy phiên đăng nhập."));

        if (!token.getUser().getId().equals(userId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCESS_DENIED",
                    "Bạn không có quyền thu hồi phiên đăng nhập của người dùng khác.");
        }

        if (!token.isRevoked()) {
            token.setRevokedAt(Instant.now());
            token.setRevokedReason(RevokeReason.USER_SESSION_REVOKED);
            refreshTokenRepository.save(token);
        }
    }

    public long getRefreshExpirationSeconds() {
        return refreshExpirationMs / 1000L;
    }

    private IssuedRefreshToken createToken(User user, String familyId, String ipAddress, String userAgent) {
        String rawToken = HashUtil.generateSecureToken(32);
        String tokenHash = HashUtil.sha256Hex(rawToken);
        Instant now = Instant.now();

        RefreshToken entity = RefreshToken.builder()
                .user(user)
                .tokenHash(tokenHash)
                .familyId(familyId)
                .issuedAt(now)
                .expiresAt(now.plusMillis(refreshExpirationMs))
                .lastUsedAt(now)
                .ipAddress(ipAddress)
                .userAgent(userAgent)
                .deviceLabel(DeviceUtil.parseDeviceLabel(userAgent))
                .build();

        RefreshToken saved = refreshTokenRepository.save(entity);
        return new IssuedRefreshToken(rawToken, saved);
    }
}
