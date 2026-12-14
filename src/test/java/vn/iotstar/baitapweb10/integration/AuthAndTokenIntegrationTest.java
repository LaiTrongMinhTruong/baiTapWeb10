package vn.iotstar.baitapweb10.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import vn.iotstar.baitapweb10.entity.OtpPurpose;
import vn.iotstar.baitapweb10.entity.RefreshToken;
import vn.iotstar.baitapweb10.entity.RevokeReason;
import vn.iotstar.baitapweb10.entity.Role;
import vn.iotstar.baitapweb10.entity.User;
import vn.iotstar.baitapweb10.repository.OtpCodeRepository;
import vn.iotstar.baitapweb10.repository.RefreshTokenRepository;
import vn.iotstar.baitapweb10.repository.RevokedAccessTokenRepository;
import vn.iotstar.baitapweb10.repository.UserRepository;
import vn.iotstar.baitapweb10.service.CloudinaryService;
import vn.iotstar.baitapweb10.service.EmailService;
import vn.iotstar.baitapweb10.service.JwtService;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthAndTokenIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private RevokedAccessTokenRepository revokedAccessTokenRepository;

    @Autowired
    private OtpCodeRepository otpCodeRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private EmailService emailService;

    @MockitoBean
    private CloudinaryService cloudinaryService;

    private User adminUser;
    private User normalUser;
    private User lockedUser;

    @BeforeEach
    void setUp() {
        revokedAccessTokenRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        otpCodeRepository.deleteAll();
        userRepository.deleteAll();

        adminUser = userRepository.save(User.builder()
                .email("admin@vaulta.test")
                .fullName("Admin Test")
                .password(passwordEncoder.encode("Admin@123456"))
                .role(Role.ADMIN)
                .emailVerified(true)
                .locked(false)
                .build());

        normalUser = userRepository.save(User.builder()
                .email("user@vaulta.test")
                .fullName("User Test")
                .password(passwordEncoder.encode("User@123456"))
                .role(Role.USER)
                .emailVerified(true)
                .locked(false)
                .build());

        lockedUser = userRepository.save(User.builder()
                .email("locked@vaulta.test")
                .fullName("Locked Test")
                .password(passwordEncoder.encode("User@123456"))
                .role(Role.USER)
                .emailVerified(true)
                .locked(true)
                .build());
    }

    @Test
    void signupVerifyLoginAndAccessProtectedEndpoints() throws Exception {
        doNothing().when(emailService).sendOtpEmail(any(), any(), any(), any());

        mockMvc.perform(post("/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Nguyễn Văn Mới",
                                "email", "newuser@vaulta.test",
                                "password", "Secure@123",
                                "confirmPassword", "Secure@123"
                        ))))
                .andExpect(status().isCreated());

        ArgumentCaptor<String> otpCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendOtpEmail(eq("newuser@vaulta.test"), eq("Nguyễn Văn Mới"),
                otpCaptor.capture(), eq(OtpPurpose.VERIFY_EMAIL));
        String otp = otpCaptor.getValue();
        assertThat(otp).matches("\\d{6}");

        mockMvc.perform(post("/auth/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "newuser@vaulta.test",
                                "otp", otp
                        ))))
                .andExpect(status().isOk());

        LoginPair login = performLogin("newuser@vaulta.test", "Secure@123");
        assertThat(login.accessToken()).isNotBlank();
        assertThat(login.refreshCookie()).isNotNull();
        assertThat(login.setCookieHeader()).contains("HttpOnly").contains("SameSite=Strict").contains("Path=/auth");

        mockMvc.perform(get("/users/me")
                        .header("Authorization", "Bearer " + login.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("newuser@vaulta.test"));

        mockMvc.perform(get("/users")
                        .header("Authorization", "Bearer " + login.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4));
    }

    @Test
    void exceptionMappingMatchesSlideTable() throws Exception {
        // 1. BadCredentials -> 401
        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "user@vaulta.test",
                                "password", "WrongPass@123"
                        ))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));

        // 2. AccountStatus (locked) -> 403
        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "locked@vaulta.test",
                                "password", "User@123456"
                        ))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_LOCKED"));

        // 3. AccessDenied (USER calling admin endpoint) -> 403
        LoginPair userLogin = performLogin("user@vaulta.test", "User@123456");
        mockMvc.perform(get("/api/admin/users")
                        .header("Authorization", "Bearer " + userLogin.accessToken()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        // 4. Invalid signature -> 401
        String tampered = userLogin.accessToken().substring(0, userLogin.accessToken().length() - 3) + "xyz";
        mockMvc.perform(get("/users/me")
                        .header("Authorization", "Bearer " + tampered))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN_SIGNATURE"));

        // 5. Expired JWT -> 401
        String expiredToken = jwtService.generateAccessToken(normalUser, -5_000L);
        mockMvc.perform(get("/users/me")
                        .header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_EXPIRED"));
    }

    @Test
    void refreshRotationAndReuseDetectionRevokesEntireFamily() throws Exception {
        LoginPair first = performLogin("user@vaulta.test", "User@123456");

        // Rotate refresh token
        MvcResult refreshRes = mockMvc.perform(post("/auth/refresh")
                        .cookie(first.refreshCookie())
                        .header("X-Requested-With", "XMLHttpRequest"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn();

        Cookie secondCookie = extractRefreshCookie(refreshRes);
        assertThat(secondCookie).isNotNull();
        assertThat(secondCookie.getValue()).isNotEqualTo(first.refreshCookie().getValue());

        // Replay old refresh token -> 401 and entire family revoked with REUSE_DETECTED
        mockMvc.perform(post("/auth/refresh")
                        .cookie(first.refreshCookie())
                        .header("X-Requested-With", "XMLHttpRequest"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_REVOKED"));

        List<RefreshToken> allTokens = refreshTokenRepository.findAll();
        assertThat(allTokens).hasSize(2);
        assertThat(allTokens).allMatch(RefreshToken::isRevoked);
        assertThat(allTokens).anyMatch(t -> t.getRevokedReason() == RevokeReason.ROTATED);
        assertThat(allTokens).anyMatch(t -> t.getRevokedReason() == RevokeReason.REUSE_DETECTED);

        // Even the newer rotated token must now fail
        mockMvc.perform(post("/auth/refresh")
                        .cookie(secondCookie)
                        .header("X-Requested-With", "XMLHttpRequest"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutBlacklistsAccessTokenAndRevokesRefreshToken() throws Exception {
        LoginPair login = performLogin("user@vaulta.test", "User@123456");

        mockMvc.perform(post("/auth/logout")
                        .header("Authorization", "Bearer " + login.accessToken())
                        .header("X-Requested-With", "XMLHttpRequest")
                        .cookie(login.refreshCookie()))
                .andExpect(status().isOk());

        assertThat(revokedAccessTokenRepository.count()).isEqualTo(1);

        mockMvc.perform(get("/users/me")
                        .header("Authorization", "Bearer " + login.accessToken()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_REVOKED"));
    }

    @Test
    void adminCanListLockUserAndRevokeTokensImmediately() throws Exception {
        LoginPair adminLogin = performLogin("admin@vaulta.test", "Admin@123456");
        LoginPair userLogin = performLogin("user@vaulta.test", "User@123456");

        mockMvc.perform(get("/api/admin/tokens")
                        .header("Authorization", "Bearer " + adminLogin.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        // Lock user -> revokes tokens + subsequent access returns 403 or 401
        mockMvc.perform(patch("/api/admin/users/" + normalUser.getId() + "/lock")
                        .header("Authorization", "Bearer " + adminLogin.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("locked", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.locked").value(true));

        // Direct token without sid still blocked with 403 LockedException
        String tokenWithoutSid = jwtService.generateAccessToken(normalUser);
        mockMvc.perform(get("/users/me")
                        .header("Authorization", "Bearer " + tokenWithoutSid))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_LOCKED"));

        // Existing session token is rejected immediately
        mockMvc.perform(get("/users/me")
                        .header("Authorization", "Bearer " + userLogin.accessToken()))
                .andExpect(status().isUnauthorized());
    }

    private LoginPair performLogin(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        String accessToken = json.get("token").asText();
        String setCookieHeader = result.getResponse().getHeader("Set-Cookie");
        Cookie refreshCookie = extractRefreshCookie(result);
        return new LoginPair(accessToken, refreshCookie, setCookieHeader);
    }

    private Cookie extractRefreshCookie(MvcResult result) {
        List<String> headers = result.getResponse().getHeaders("Set-Cookie");
        for (String header : headers) {
            if (header.startsWith("vaulta_rt=")) {
                String value = header.substring("vaulta_rt=".length()).split(";", 2)[0];
                return new Cookie("vaulta_rt", value);
            }
        }
        return null;
    }

    private record LoginPair(String accessToken, Cookie refreshCookie, String setCookieHeader) {
    }
}
