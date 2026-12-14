package vn.iotstar.baitapweb10.service;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.iotstar.baitapweb10.dto.ForgotPasswordRequest;
import vn.iotstar.baitapweb10.dto.LoginUserModel;
import vn.iotstar.baitapweb10.dto.RegisterUserModel;
import vn.iotstar.baitapweb10.dto.ResendOtpRequest;
import vn.iotstar.baitapweb10.dto.ResetPasswordRequest;
import vn.iotstar.baitapweb10.dto.VerifyOtpRequest;
import vn.iotstar.baitapweb10.entity.OtpPurpose;
import vn.iotstar.baitapweb10.entity.RevokeReason;
import vn.iotstar.baitapweb10.entity.Role;
import vn.iotstar.baitapweb10.entity.User;
import vn.iotstar.baitapweb10.exception.ApiException;
import vn.iotstar.baitapweb10.repository.UserRepository;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class AuthenticationService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final OtpService otpService;
    private final RateLimitService rateLimitService;
    private final TokenManagementService tokenManagementService;

    @Transactional
    public User signup(RegisterUserModel input) {
        if (!input.password().equals(input.confirmPassword())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PASSWORD_MISMATCH",
                    "Mật khẩu xác nhận không khớp.");
        }

        String normalizedEmail = input.email().trim().toLowerCase();
        Optional<User> existingOpt = userRepository.findByEmailIgnoreCase(normalizedEmail);

        User user;
        if (existingOpt.isPresent()) {
            User existing = existingOpt.get();
            if (existing.isEmailVerified()) {
                throw new ApiException(HttpStatus.CONFLICT, "EMAIL_ALREADY_EXISTS",
                        "Địa chỉ email này đã được đăng ký. Vui lòng đăng nhập hoặc sử dụng email khác.");
            }
            existing.setFullName(input.fullName().trim());
            existing.setPassword(passwordEncoder.encode(input.password()));
            user = userRepository.save(existing);
        } else {
            user = User.builder()
                    .fullName(input.fullName().trim())
                    .email(normalizedEmail)
                    .password(passwordEncoder.encode(input.password()))
                    .role(Role.USER)
                    .emailVerified(false)
                    .locked(false)
                    .build();
            user = userRepository.save(user);
        }

        otpService.issueOtp(user.getEmail(), user.getFullName(), OtpPurpose.VERIFY_EMAIL);
        return user;
    }

    @Transactional
    public User verifyEmail(VerifyOtpRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND",
                        "Không tìm thấy tài khoản với email này."));

        if (user.isEmailVerified()) {
            return user;
        }

        otpService.verifyAndConsume(normalizedEmail, OtpPurpose.VERIFY_EMAIL, request.otp());
        user.setEmailVerified(true);
        return userRepository.save(user);
    }

    @Transactional
    public void resendOtp(ResendOtpRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        OtpPurpose purpose = request.purpose() != null ? request.purpose() : OtpPurpose.VERIFY_EMAIL;

        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND",
                        "Không tìm thấy tài khoản với email này."));

        if (purpose == OtpPurpose.VERIFY_EMAIL && user.isEmailVerified()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ALREADY_VERIFIED",
                    "Email này đã được xác thực trước đó. Bạn có thể đăng nhập ngay.");
        }

        otpService.issueOtp(user.getEmail(), user.getFullName(), purpose);
    }

    public User authenticate(LoginUserModel input, String ipAddress) {
        String normalizedEmail = input.email().trim().toLowerCase();
        rateLimitService.checkLoginAllowed(normalizedEmail, ipAddress);

        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(normalizedEmail, input.password())
            );
            rateLimitService.clearLoginFailures(normalizedEmail, ipAddress);
        } catch (BadCredentialsException ex) {
            rateLimitService.recordLoginFailure(normalizedEmail, ipAddress);
            throw ex;
        }

        return userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new BadCredentialsException("Email hoặc mật khẩu không chính xác."));
    }

    @Transactional
    public void forgotPassword(ForgotPasswordRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        Optional<User> userOpt = userRepository.findByEmailIgnoreCase(normalizedEmail);
        if (userOpt.isEmpty()) {
            return;
        }
        User user = userOpt.get();
        if (user.isLocked()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_LOCKED",
                    "Tài khoản đang bị khóa, không thể đặt lại mật khẩu.");
        }
        otpService.issueOtp(user.getEmail(), user.getFullName(), OtpPurpose.RESET_PASSWORD);
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        if (!request.newPassword().equals(request.confirmPassword())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PASSWORD_MISMATCH",
                    "Mật khẩu xác nhận không khớp.");
        }

        String normalizedEmail = request.email().trim().toLowerCase();
        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND",
                        "Không tìm thấy tài khoản với email này."));

        otpService.verifyAndConsume(normalizedEmail, OtpPurpose.RESET_PASSWORD, request.otp());

        user.setPassword(passwordEncoder.encode(request.newPassword()));
        if (!user.isEmailVerified()) {
            user.setEmailVerified(true);
        }
        userRepository.save(user);

        tokenManagementService.revokeAllForUser(user.getId(), RevokeReason.PASSWORD_CHANGED);
    }
}
