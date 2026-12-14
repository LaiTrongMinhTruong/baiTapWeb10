package vn.iotstar.baitapweb10.service;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSSigner;
import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import jakarta.annotation.PostConstruct;
import lombok.Getter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import vn.iotstar.baitapweb10.entity.User;
import vn.iotstar.baitapweb10.exception.InvalidTokenSignatureException;
import vn.iotstar.baitapweb10.exception.TokenExpiredException;

import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@Service
public class JwtService {

    private static final String TOKEN_TYPE_CLAIM = "typ";
    private static final String ACCESS_TOKEN_TYPE = "access";

    private final String issuer;
    private final String secretKeyConfig;
    @Getter
    private final long expirationTime;

    private byte[] secretBytes;
    private JWSSigner signer;
    private JWSVerifier verifier;

    public JwtService(
            @Value("${security.jwt.issuer:vaulta-auth}") String issuer,
            @Value("${security.jwt.secret-key:}") String secretKeyConfig,
            @Value("${security.jwt.expiration-time:900000}") long expirationTime) {
        this.issuer = issuer;
        this.secretKeyConfig = secretKeyConfig;
        this.expirationTime = expirationTime;
    }

    @PostConstruct
    public void init() {
        if (secretKeyConfig == null || secretKeyConfig.isBlank()) {
            throw new IllegalStateException(
                    "Thiếu cấu hình security.jwt.secret-key. Vui lòng tạo src/main/resources/application-local.properties " +
                    "từ application-local.properties.example hoặc đặt biến môi trường JWT_SECRET_KEY (tối thiểu 32 byte).");
        }
        this.secretBytes = decodeSecret(secretKeyConfig.trim());
        if (this.secretBytes.length < 32) {
            throw new IllegalStateException(
                    "Khóa bí mật security.jwt.secret-key phải có độ dài tối thiểu 256-bit (32 byte) cho thuật toán HS256.");
        }
        try {
            this.signer = new MACSigner(this.secretBytes);
            this.verifier = new MACVerifier(this.secretBytes);
        } catch (JOSEException e) {
            throw new IllegalStateException("Không thể khởi tạo bộ ký/xác thực Nimbus HMAC", e);
        }
    }

    public String generateAccessToken(User user) {
        return generateAccessToken(user, null, expirationTime);
    }

    public String generateAccessToken(User user, String sessionFamilyId) {
        return generateAccessToken(user, sessionFamilyId, expirationTime);
    }

    public String generateAccessToken(User user, long customExpirationMs) {
        return generateAccessToken(user, null, customExpirationMs);
    }

    public String generateAccessToken(User user, String sessionFamilyId, long customExpirationMs) {
        Instant now = Instant.now();
        Instant expiry = now.plusMillis(customExpirationMs);

        JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.HS256)
                .type(JOSEObjectType.JWT)
                .build();

        JWTClaimsSet.Builder claimsBuilder = new JWTClaimsSet.Builder()
                .issuer(issuer)
                .subject(user.getEmail())
                .issueTime(Date.from(now))
                .expirationTime(Date.from(expiry))
                .jwtID(UUID.randomUUID().toString())
                .claim("uid", user.getId())
                .claim("roles", List.of("ROLE_" + user.getRole().name()))
                .claim(TOKEN_TYPE_CLAIM, ACCESS_TOKEN_TYPE);

        if (sessionFamilyId != null && !sessionFamilyId.isBlank()) {
            claimsBuilder.claim("sid", sessionFamilyId);
        }

        SignedJWT signedJWT = new SignedJWT(header, claimsBuilder.build());
        try {
            signedJWT.sign(signer);
            return signedJWT.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException("Không thể ký JWT bằng Nimbus", e);
        }
    }

    public JWTClaimsSet parseAndValidate(String token) {
        if (token == null || token.isBlank()) {
            throw new InvalidTokenSignatureException("Token xác thực không được để trống.");
        }

        SignedJWT signedJWT;
        try {
            signedJWT = SignedJWT.parse(token);
        } catch (ParseException e) {
            throw new InvalidTokenSignatureException("Định dạng JWT không hợp lệ.", e);
        }

        if (!JWSAlgorithm.HS256.equals(signedJWT.getHeader().getAlgorithm())) {
            throw new InvalidTokenSignatureException("Thuật toán ký JWT không được hỗ trợ.");
        }

        try {
            if (!signedJWT.verify(verifier)) {
                throw new InvalidTokenSignatureException("Chữ ký JWT không hợp lệ.");
            }
        } catch (JOSEException e) {
            throw new InvalidTokenSignatureException("Không thể xác minh chữ ký JWT.", e);
        }

        JWTClaimsSet claims;
        try {
            claims = signedJWT.getJWTClaimsSet();
        } catch (ParseException e) {
            throw new InvalidTokenSignatureException("Không thể đọc nội dung payload JWT.", e);
        }

        Date expiration = claims.getExpirationTime();
        if (expiration == null || expiration.toInstant().isBefore(Instant.now())) {
            throw new TokenExpiredException("Phiên đăng nhập (JWT) đã hết hạn.");
        }

        if (!issuer.equals(claims.getIssuer())) {
            throw new InvalidTokenSignatureException("Issuer của JWT không khớp.");
        }

        Object typ = claims.getClaim(TOKEN_TYPE_CLAIM);
        if (!ACCESS_TOKEN_TYPE.equals(typ)) {
            throw new InvalidTokenSignatureException("Loại token không hợp lệ.");
        }

        if (claims.getSubject() == null || claims.getSubject().isBlank()
                || claims.getJWTID() == null || claims.getJWTID().isBlank()) {
            throw new InvalidTokenSignatureException("JWT thiếu thông tin định danh bắt buộc.");
        }

        return claims;
    }

    public String extractUsername(String token) {
        return parseAndValidate(token).getSubject();
    }

    public String extractJti(String token) {
        return parseAndValidate(token).getJWTID();
    }

    public String extractSessionId(String token) {
        Object sid = parseAndValidate(token).getClaim("sid");
        return sid != null ? sid.toString() : null;
    }

    public Instant extractExpiration(String token) {
        return parseAndValidate(token).getExpirationTime().toInstant();
    }

    public boolean isTokenValid(String token, UserDetails userDetails) {
        JWTClaimsSet claims = parseAndValidate(token);
        return claims.getSubject().equalsIgnoreCase(userDetails.getUsername());
    }

    private byte[] decodeSecret(String raw) {
        if (raw.matches("^[0-9a-fA-F]+$") && raw.length() >= 64 && raw.length() % 2 == 0) {
            return HexFormat.of().parseHex(raw);
        }
        try {
            byte[] decoded = Base64.getDecoder().decode(raw);
            if (decoded.length >= 32) {
                return decoded;
            }
        } catch (IllegalArgumentException ignored) {
            // Không phải Base64, dùng UTF-8 bytes
        }
        return raw.getBytes(StandardCharsets.UTF_8);
    }
}
