package vn.iotstar.baitapweb10.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.iotstar.baitapweb10.repository.OtpCodeRepository;
import vn.iotstar.baitapweb10.repository.RefreshTokenRepository;
import vn.iotstar.baitapweb10.repository.RevokedAccessTokenRepository;

import java.time.Duration;
import java.time.Instant;

@Slf4j
@Component
@RequiredArgsConstructor
public class TokenCleanupScheduler {

    private final RevokedAccessTokenRepository revokedAccessTokenRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final OtpCodeRepository otpCodeRepository;

    @Scheduled(cron = "0 0 * * * *")
    @Transactional
    public void cleanupExpiredRecords() {
        Instant now = Instant.now();
        int removedBlacklist = revokedAccessTokenRepository.deleteExpiredTokens(now);
        int removedRefresh = refreshTokenRepository.deleteExpiredBefore(now.minus(Duration.ofDays(30)));
        int removedOtps = otpCodeRepository.deleteExpiredOtps(now.minus(Duration.ofDays(1)));

        if (removedBlacklist > 0 || removedRefresh > 0 || removedOtps > 0) {
            log.info("Token cleanup removed {} blacklisted access tokens, {} old refresh tokens, {} expired OTPs",
                    removedBlacklist, removedRefresh, removedOtps);
        }
    }
}
