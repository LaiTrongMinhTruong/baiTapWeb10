package vn.iotstar.baitapweb10.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.iotstar.baitapweb10.dto.AdminStatsResponse;
import vn.iotstar.baitapweb10.dto.AdminTokenResponse;
import vn.iotstar.baitapweb10.dto.PageResponse;
import vn.iotstar.baitapweb10.dto.UserProfileResponse;
import vn.iotstar.baitapweb10.entity.RefreshToken;
import vn.iotstar.baitapweb10.entity.RevokeReason;
import vn.iotstar.baitapweb10.entity.User;
import vn.iotstar.baitapweb10.exception.ApiException;
import vn.iotstar.baitapweb10.repository.RefreshTokenRepository;
import vn.iotstar.baitapweb10.repository.RevokedAccessTokenRepository;
import vn.iotstar.baitapweb10.repository.UserRepository;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class AdminService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final RevokedAccessTokenRepository revokedAccessTokenRepository;
    private final TokenManagementService tokenManagementService;

    @Transactional(readOnly = true)
    public AdminStatsResponse getStats() {
        Instant now = Instant.now();
        return new AdminStatsResponse(
                userRepository.count(),
                userRepository.countByLockedTrue(),
                refreshTokenRepository.countByRevokedAtIsNullAndExpiresAtAfter(now),
                refreshTokenRepository.countByRevokedAtIsNotNull(),
                revokedAccessTokenRepository.count()
        );
    }

    @Transactional(readOnly = true)
    public PageResponse<UserProfileResponse> listUsers(String keyword, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 50);
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt"));

        Instant now = Instant.now();
        Page<UserProfileResponse> result = userRepository.searchUsers(keyword, pageable)
                .map(u -> UserProfileResponse.from(
                        u,
                        refreshTokenRepository.countByUserIdAndRevokedAtIsNullAndExpiresAtAfter(u.getId(), now)));
        return PageResponse.from(result);
    }

    @Transactional
    public UserProfileResponse setUserLocked(Long adminUserId, Long targetUserId, boolean locked) {
        if (adminUserId.equals(targetUserId) && locked) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CANNOT_LOCK_SELF",
                    "Bạn không thể tự khóa tài khoản quản trị của chính mình.");
        }

        User target = userRepository.findById(targetUserId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND",
                        "Không tìm thấy người dùng."));

        target.setLocked(locked);
        User saved = userRepository.save(target);

        if (locked) {
            tokenManagementService.revokeAllForUser(saved.getId(), RevokeReason.ACCOUNT_LOCKED);
        }

        long activeCount = refreshTokenRepository
                .countByUserIdAndRevokedAtIsNullAndExpiresAtAfter(saved.getId(), Instant.now());
        return UserProfileResponse.from(saved, activeCount);
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminTokenResponse> listTokens(String keyword, String status, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 50);
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "issuedAt"));

        Instant now = Instant.now();
        String normalizedStatus = (status == null || status.isBlank()) ? "ALL" : status.trim().toUpperCase();
        Page<AdminTokenResponse> result = refreshTokenRepository
                .searchAdminTokens(keyword, normalizedStatus, now, pageable)
                .map(rt -> AdminTokenResponse.from(rt, now));
        return PageResponse.from(result);
    }

    @Transactional
    public void revokeTokenById(Long tokenId) {
        RefreshToken token = refreshTokenRepository.findById(tokenId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "TOKEN_NOT_FOUND",
                        "Không tìm thấy refresh token."));

        if (!token.isRevoked()) {
            token.setRevokedAt(Instant.now());
            token.setRevokedReason(RevokeReason.ADMIN);
            refreshTokenRepository.save(token);
        }
    }

    @Transactional
    public int revokeAllTokensForUser(Long targetUserId) {
        if (!userRepository.existsById(targetUserId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND",
                    "Không tìm thấy người dùng.");
        }
        return tokenManagementService.revokeAllForUser(targetUserId, RevokeReason.ADMIN);
    }
}
