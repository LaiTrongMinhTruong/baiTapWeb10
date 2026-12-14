package vn.iotstar.baitapweb10.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.iotstar.baitapweb10.dto.ForgotPasswordRequest;
import vn.iotstar.baitapweb10.dto.LoginResponse;
import vn.iotstar.baitapweb10.dto.LoginUserModel;
import vn.iotstar.baitapweb10.dto.MessageResponse;
import vn.iotstar.baitapweb10.dto.RegisterUserModel;
import vn.iotstar.baitapweb10.dto.ResendOtpRequest;
import vn.iotstar.baitapweb10.dto.ResetPasswordRequest;
import vn.iotstar.baitapweb10.dto.UserProfileResponse;
import vn.iotstar.baitapweb10.dto.VerifyOtpRequest;
import vn.iotstar.baitapweb10.entity.RevokeReason;
import vn.iotstar.baitapweb10.entity.User;
import vn.iotstar.baitapweb10.service.AuthenticationService;
import vn.iotstar.baitapweb10.service.JwtService;
import vn.iotstar.baitapweb10.service.TokenManagementService;
import vn.iotstar.baitapweb10.service.UserService;
import vn.iotstar.baitapweb10.util.CookieUtil;
import vn.iotstar.baitapweb10.util.DeviceUtil;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthenticationController {

    private final AuthenticationService authenticationService;
    private final JwtService jwtService;
    private final TokenManagementService tokenManagementService;
    private final UserService userService;
    private final CookieUtil cookieUtil;

    @PostMapping("/signup")
    public ResponseEntity<MessageResponse> signup(@Valid @RequestBody RegisterUserModel request) {
        authenticationService.signup(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new MessageResponse("Đăng ký thành công. Mã OTP xác thực đã được gửi tới email của bạn."));
    }

    @PostMapping("/verify-otp")
    public ResponseEntity<MessageResponse> verifyOtp(@Valid @RequestBody VerifyOtpRequest request) {
        authenticationService.verifyEmail(request);
        return ResponseEntity.ok(new MessageResponse("Xác thực email thành công. Bạn có thể đăng nhập ngay bây giờ."));
    }

    @PostMapping("/resend-otp")
    public ResponseEntity<MessageResponse> resendOtp(@Valid @RequestBody ResendOtpRequest request) {
        authenticationService.resendOtp(request);
        return ResponseEntity.ok(new MessageResponse("Mã OTP mới đã được gửi tới email của bạn."));
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(
            @Valid @RequestBody LoginUserModel request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        String ip = DeviceUtil.extractClientIp(httpRequest);
        String ua = DeviceUtil.extractUserAgent(httpRequest);

        User authenticatedUser = authenticationService.authenticate(request, ip);
        TokenManagementService.IssuedRefreshToken issuedRefresh =
                tokenManagementService.issueRefreshToken(authenticatedUser, ip, ua);

        String accessToken = jwtService.generateAccessToken(
                authenticatedUser, issuedRefresh.entity().getFamilyId());

        cookieUtil.setRefreshCookie(
                httpResponse,
                issuedRefresh.rawToken(),
                tokenManagementService.getRefreshExpirationSeconds());

        UserProfileResponse profile = userService.getProfile(authenticatedUser);
        LoginResponse body = new LoginResponse(accessToken, jwtService.getExpirationTime(), profile);
        return ResponseEntity.ok(body);
    }

    @PostMapping("/refresh")
    public ResponseEntity<LoginResponse> refresh(
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        cookieUtil.verifySameOriginForCookieEndpoint(httpRequest);
        String rawRefreshToken = cookieUtil.extractRefreshCookie(httpRequest);
        String ip = DeviceUtil.extractClientIp(httpRequest);
        String ua = DeviceUtil.extractUserAgent(httpRequest);

        try {
            TokenManagementService.RotatedTokens rotated =
                    tokenManagementService.rotateRefreshToken(rawRefreshToken, ip, ua);
            cookieUtil.setRefreshCookie(
                    httpResponse,
                    rotated.rawRefreshToken(),
                    tokenManagementService.getRefreshExpirationSeconds());

            UserProfileResponse profile = userService.getProfile(rotated.user());
            return ResponseEntity.ok(new LoginResponse(rotated.accessToken(), rotated.expiresIn(), profile));
        } catch (RuntimeException ex) {
            cookieUtil.clearRefreshCookie(httpResponse);
            throw ex;
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<MessageResponse> logout(
            @AuthenticationPrincipal User currentUser,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        cookieUtil.verifySameOriginForCookieEndpoint(httpRequest);
        String rawRefresh = cookieUtil.extractRefreshCookie(httpRequest);
        tokenManagementService.revokeByRawRefreshToken(rawRefresh, RevokeReason.LOGOUT);

        String bearer = cookieUtil.extractBearerToken(httpRequest);
        if (bearer != null && currentUser != null) {
            tokenManagementService.blacklistAccessToken(bearer, currentUser, RevokeReason.LOGOUT.name());
        }

        cookieUtil.clearRefreshCookie(httpResponse);
        return ResponseEntity.ok(new MessageResponse("Đăng xuất thành công."));
    }

    @PostMapping("/logout-all")
    public ResponseEntity<MessageResponse> logoutAll(
            @AuthenticationPrincipal User currentUser,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        tokenManagementService.revokeAllForUser(currentUser.getId(), RevokeReason.LOGOUT_ALL);

        String bearer = cookieUtil.extractBearerToken(httpRequest);
        tokenManagementService.blacklistAccessToken(bearer, currentUser, RevokeReason.LOGOUT_ALL.name());

        cookieUtil.clearRefreshCookie(httpResponse);
        return ResponseEntity.ok(new MessageResponse("Đã đăng xuất khỏi tất cả các thiết bị."));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<MessageResponse> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        authenticationService.forgotPassword(request);
        return ResponseEntity.ok(new MessageResponse(
                "Nếu email tồn tại trong hệ thống, mã OTP đặt lại mật khẩu đã được gửi tới hộp thư của bạn."));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<MessageResponse> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authenticationService.resetPassword(request);
        return ResponseEntity.ok(new MessageResponse(
                "Đặt lại mật khẩu thành công. Toàn bộ phiên đăng nhập cũ đã được đóng."));
    }
}
