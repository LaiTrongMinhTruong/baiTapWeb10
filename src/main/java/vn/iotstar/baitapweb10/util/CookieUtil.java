package vn.iotstar.baitapweb10.util;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import vn.iotstar.baitapweb10.exception.ApiException;

import java.net.URI;

@Component
public class CookieUtil {

    private final String cookieName;
    private final boolean cookieSecure;

    public CookieUtil(
            @Value("${security.jwt.cookie-name:vaulta_rt}") String cookieName,
            @Value("${security.jwt.cookie-secure:false}") boolean cookieSecure) {
        this.cookieName = cookieName;
        this.cookieSecure = cookieSecure;
    }

    public void setRefreshCookie(HttpServletResponse response, String rawToken, long maxAgeSeconds) {
        ResponseCookie cookie = ResponseCookie.from(cookieName, rawToken)
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Strict")
                .path("/auth")
                .maxAge(maxAgeSeconds)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    public void clearRefreshCookie(HttpServletResponse response) {
        ResponseCookie cookie = ResponseCookie.from(cookieName, "")
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Strict")
                .path("/auth")
                .maxAge(0)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    public String extractRefreshCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (cookieName.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    public String extractBearerToken(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith("Bearer ")) {
            return header.substring(7).trim();
        }
        return null;
    }

    public void verifySameOriginForCookieEndpoint(HttpServletRequest request) {
        String origin = request.getHeader("Origin");
        if (origin == null || origin.isBlank()) {
            return;
        }
        try {
            URI uri = URI.create(origin);
            String host = uri.getHost();
            int port = uri.getPort();
            String serverName = request.getServerName();
            int serverPort = request.getServerPort();
            boolean sameHost = serverName.equalsIgnoreCase(host)
                    || ("localhost".equalsIgnoreCase(serverName) && "127.0.0.1".equals(host))
                    || ("127.0.0.1".equals(serverName) && "localhost".equalsIgnoreCase(host));
            boolean samePort = (port == -1 && (serverPort == 80 || serverPort == 443)) || port == serverPort;
            if (!sameHost || !samePort) {
                throw new ApiException(HttpStatus.FORBIDDEN, "CSRF_ORIGIN_MISMATCH",
                        "Yêu cầu bị từ chối do nguồn gốc (Origin) không hợp lệ.");
            }
        } catch (IllegalArgumentException e) {
            throw new ApiException(HttpStatus.FORBIDDEN, "CSRF_ORIGIN_MISMATCH",
                    "Header Origin không hợp lệ.");
        }
    }
}
