package vn.iotstar.baitapweb10.service;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import vn.iotstar.baitapweb10.entity.Role;
import vn.iotstar.baitapweb10.entity.User;
import vn.iotstar.baitapweb10.exception.InvalidTokenSignatureException;
import vn.iotstar.baitapweb10.exception.TokenExpiredException;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET_HEX = "a1b2c3d4e5f60718293a4b5c6d7e8f90a1b2c3d4e5f60718293a4b5c6d7e8f90";
    private static final String OTHER_SECRET_HEX = "f0e1d2c3b4a5968778695a4b3c2d1e0ff0e1d2c3b4a5968778695a4b3c2d1e0f";
    private static final String ISSUER = "vaulta-auth-test";

    private JwtService jwtService;
    private User sampleUser;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService(ISSUER, SECRET_HEX, 900_000L);
        jwtService.init();

        sampleUser = User.builder()
                .id(42L)
                .email("minh.anh@vaulta.vn")
                .fullName("Nguyễn Minh Anh")
                .password("encoded")
                .role(Role.USER)
                .emailVerified(true)
                .locked(false)
                .build();
    }

    @Test
    @DisplayName("Sinh và xác thực JWT hợp lệ bằng Nimbus HS256 với đầy đủ claims")
    void generateAndValidateValidToken() throws Exception {
        String token = jwtService.generateAccessToken(sampleUser);

        assertThat(token).isNotBlank();
        assertThat(token.split("\\.")).hasSize(3);

        JWTClaimsSet claims = jwtService.parseAndValidate(token);
        assertThat(claims.getIssuer()).isEqualTo(ISSUER);
        assertThat(claims.getSubject()).isEqualTo("minh.anh@vaulta.vn");
        assertThat(claims.getJWTID()).isNotBlank();
        assertThat(claims.getLongClaim("uid")).isEqualTo(42L);
        assertThat(claims.getStringListClaim("roles")).containsExactly("ROLE_USER");
        assertThat(claims.getStringClaim("typ")).isEqualTo("access");

        assertThat(jwtService.extractUsername(token)).isEqualTo("minh.anh@vaulta.vn");
        assertThat(jwtService.extractJti(token)).isEqualTo(claims.getJWTID());
        assertThat(jwtService.isTokenValid(token, sampleUser)).isTrue();
    }

    @Test
    @DisplayName("Từ chối JWT khi chữ ký được tạo bởi secret khác")
    void rejectTokenWithWrongSignature() {
        JwtService otherService = new JwtService(ISSUER, OTHER_SECRET_HEX, 900_000L);
        otherService.init();
        String forgedToken = otherService.generateAccessToken(sampleUser);

        assertThatThrownBy(() -> jwtService.parseAndValidate(forgedToken))
                .isInstanceOf(InvalidTokenSignatureException.class);
    }

    @Test
    @DisplayName("Từ chối JWT khi payload bị sửa đổi")
    void rejectTokenWithTamperedPayload() {
        String validToken = jwtService.generateAccessToken(sampleUser);
        String[] parts = validToken.split("\\.");

        String fakePayloadJson = "{\"sub\":\"admin@vaulta.vn\",\"iss\":\"" + ISSUER + "\",\"typ\":\"access\",\"jti\":\"123\",\"exp\":9999999999}";
        String tamperedPayload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(fakePayloadJson.getBytes(StandardCharsets.UTF_8));
        String tamperedToken = parts[0] + "." + tamperedPayload + "." + parts[2];

        assertThatThrownBy(() -> jwtService.parseAndValidate(tamperedToken))
                .isInstanceOf(InvalidTokenSignatureException.class);
    }

    @Test
    @DisplayName("Từ chối JWT đã hết hạn với TokenExpiredException")
    void rejectExpiredToken() {
        String expiredToken = jwtService.generateAccessToken(sampleUser, -5_000L);

        assertThatThrownBy(() -> jwtService.parseAndValidate(expiredToken))
                .isInstanceOf(TokenExpiredException.class);
    }

    @Test
    @DisplayName("Từ chối JWT có định dạng sai hoặc sai loại token")
    void rejectMalformedOrWrongTypeToken() throws Exception {
        assertThatThrownBy(() -> jwtService.parseAndValidate("not.a.jwt"))
                .isInstanceOf(InvalidTokenSignatureException.class);

        SignedJWT wrongTyp = new SignedJWT(
                new JWSHeader(JWSAlgorithm.HS256),
                new JWTClaimsSet.Builder()
                        .issuer(ISSUER)
                        .subject(sampleUser.getEmail())
                        .jwtID(UUID.randomUUID().toString())
                        .expirationTime(new Date(System.currentTimeMillis() + 60_000))
                        .claim("typ", "refresh")
                        .claim("roles", List.of("ROLE_USER"))
                        .build()
        );
        wrongTyp.sign(new MACSigner(java.util.HexFormat.of().parseHex(SECRET_HEX)));

        assertThatThrownBy(() -> jwtService.parseAndValidate(wrongTyp.serialize()))
                .isInstanceOf(InvalidTokenSignatureException.class);
    }

    @Test
    @DisplayName("isTokenValid trả về false nếu chủ thể không khớp UserDetails")
    void tokenInvalidForDifferentUser() {
        String token = jwtService.generateAccessToken(sampleUser);
        User otherUser = User.builder()
                .id(99L)
                .email("other@vaulta.vn")
                .role(Role.USER)
                .build();

        assertThat(jwtService.isTokenValid(token, otherUser)).isFalse();
    }

    @Test
    @DisplayName("Báo lỗi cấu hình rõ ràng khi thiếu secret key")
    void throwClearErrorWhenSecretMissing() {
        JwtService unconfigured = new JwtService(ISSUER, "", 900_000L);
        assertThatThrownBy(unconfigured::init)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("security.jwt.secret-key");
    }
}
