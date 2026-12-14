package vn.iotstar.baitapweb10.service;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.iotstar.baitapweb10.entity.OtpCode;
import vn.iotstar.baitapweb10.entity.OtpPurpose;
import vn.iotstar.baitapweb10.exception.ApiException;
import vn.iotstar.baitapweb10.repository.OtpCodeRepository;
import vn.iotstar.baitapweb10.util.HashUtil;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class OtpService {

    private static final Duration OTP_TTL = Duration.ofMinutes(5);
    private static final Duration RESEND_COOLDOWN = Duration.ofSeconds(60);
    private static final int MAX_ATTEMPTS = 5;

    private final OtpCodeRepository otpCodeRepository;
    private final EmailService emailService;

    @Transactional
    public void issueOtp(String email, String recipientName, OtpPurpose purpose) {
        String normalizedEmail = email.trim().toLowerCase();
        Instant now = Instant.now();

        Optional<OtpCode> latest = otpCodeRepository
                .findTopByEmailIgnoreCaseAndPurposeOrderByCreatedAtDesc(normalizedEmail, purpose);
        if (latest.isPresent()) {
            Instant nextAllowed = latest.get().getCreatedAt().plus(RESEND_COOLDOWN);
            if (now.isBefore(nextAllowed)) {
                long remainingSeconds = Math.max(1, Duration.between(now, nextAllowed).getSeconds());
                throw new ApiException(
                        HttpStatus.TOO_MANY_REQUESTS,
                        "OTP_COOLDOWN",
                        "Vui lòng chờ " + remainingSeconds + " giây trước khi yêu cầu gửi lại mã OTP."
                );
            }
        }

        otpCodeRepository.invalidateActiveOtps(normalizedEmail, purpose, now);

        String rawCode = HashUtil.generateSixDigitOtp();
        OtpCode otp = OtpCode.builder()
                .email(normalizedEmail)
                .purpose(purpose)
                .codeHash(HashUtil.sha256Hex(rawCode))
                .createdAt(now)
                .expiresAt(now.plus(OTP_TTL))
                .attempts(0)
                .build();
        otpCodeRepository.save(otp);

        emailService.sendOtpEmail(normalizedEmail, recipientName, rawCode, purpose);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public void verifyAndConsume(String email, OtpPurpose purpose, String rawCode) {
        String normalizedEmail = email.trim().toLowerCase();
        Instant now = Instant.now();

        OtpCode otp = otpCodeRepository
                .findTopByEmailIgnoreCaseAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(normalizedEmail, purpose)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.BAD_REQUEST,
                        "OTP_NOT_FOUND",
                        "Mã OTP không tồn tại hoặc đã được sử dụng. Vui lòng yêu cầu mã mới."
                ));

        if (otp.getExpiresAt().isBefore(now)) {
            otp.setConsumedAt(now);
            otpCodeRepository.save(otp);
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "OTP_EXPIRED",
                    "Mã OTP đã hết hạn. Vui lòng yêu cầu gửi lại mã mới."
            );
        }

        if (otp.getAttempts() >= MAX_ATTEMPTS) {
            otp.setConsumedAt(now);
            otpCodeRepository.save(otp);
            throw new ApiException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "OTP_MAX_ATTEMPTS",
                    "Bạn đã nhập sai mã OTP quá 5 lần. Vui lòng yêu cầu gửi mã mới."
            );
        }

        String candidateHash = HashUtil.sha256Hex(rawCode.trim());
        if (!HashUtil.constantTimeEquals(otp.getCodeHash(), candidateHash)) {
            int newAttempts = otp.getAttempts() + 1;
            otp.setAttempts(newAttempts);
            if (newAttempts >= MAX_ATTEMPTS) {
                otp.setConsumedAt(now);
            }
            otpCodeRepository.save(otp);

            int remaining = Math.max(0, MAX_ATTEMPTS - newAttempts);
            String msg = remaining > 0
                    ? "Mã OTP không chính xác. Bạn còn " + remaining + " lần thử."
                    : "Bạn đã nhập sai mã OTP quá 5 lần. Vui lòng yêu cầu gửi mã mới.";
            throw new ApiException(HttpStatus.BAD_REQUEST, "OTP_INVALID", msg);
        }

        otp.setConsumedAt(now);
        otpCodeRepository.save(otp);
    }
}
