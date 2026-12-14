package vn.iotstar.baitapweb10.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import vn.iotstar.baitapweb10.exception.ApiException;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class RateLimitService {

    private static final int MAX_LOGIN_FAILURES = 5;
    private static final Duration LOGIN_WINDOW = Duration.ofMinutes(5);

    private final Map<String, Deque<Instant>> loginFailures = new ConcurrentHashMap<>();

    public void checkLoginAllowed(String email, String ipAddress) {
        String key = buildKey(email, ipAddress);
        Deque<Instant> timestamps = loginFailures.get(key);
        if (timestamps == null) {
            return;
        }
        synchronized (timestamps) {
            pruneOld(timestamps, Instant.now().minus(LOGIN_WINDOW));
            if (timestamps.size() >= MAX_LOGIN_FAILURES) {
                throw new ApiException(
                        HttpStatus.TOO_MANY_REQUESTS,
                        "TOO_MANY_LOGIN_ATTEMPTS",
                        "Bạn đã đăng nhập sai quá nhiều lần. Vui lòng thử lại sau ít phút."
                );
            }
        }
    }

    public void recordLoginFailure(String email, String ipAddress) {
        String key = buildKey(email, ipAddress);
        Deque<Instant> timestamps = loginFailures.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            Instant now = Instant.now();
            pruneOld(timestamps, now.minus(LOGIN_WINDOW));
            timestamps.addLast(now);
        }
    }

    public void clearLoginFailures(String email, String ipAddress) {
        loginFailures.remove(buildKey(email, ipAddress));
    }

    private void pruneOld(Deque<Instant> timestamps, Instant cutoff) {
        while (!timestamps.isEmpty() && timestamps.peekFirst().isBefore(cutoff)) {
            timestamps.pollFirst();
        }
    }

    private String buildKey(String email, String ipAddress) {
        String e = email == null ? "" : email.trim().toLowerCase();
        String ip = ipAddress == null ? "unknown" : ipAddress.trim();
        return e + "|" + ip;
    }
}
