package vn.iotstar.baitapweb10.util;

import jakarta.servlet.http.HttpServletRequest;

public final class DeviceUtil {

    private DeviceUtil() {
    }

    public static String extractClientIp(HttpServletRequest request) {
        if (request == null) {
            return "127.0.0.1";
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : "127.0.0.1";
    }

    public static String extractUserAgent(HttpServletRequest request) {
        if (request == null) {
            return "Unknown";
        }
        String ua = request.getHeader("User-Agent");
        if (ua == null || ua.isBlank()) {
            return "Unknown";
        }
        return ua.length() > 500 ? ua.substring(0, 500) : ua;
    }

    public static String parseDeviceLabel(String userAgent) {
        if (userAgent == null || userAgent.isBlank() || "Unknown".equals(userAgent)) {
            return "Thiết bị không xác định";
        }
        String ua = userAgent.toLowerCase();

        String browser;
        if (ua.contains("edg/")) {
            browser = "Microsoft Edge";
        } else if (ua.contains("opr/") || ua.contains("opera")) {
            browser = "Opera";
        } else if (ua.contains("chrome/") && !ua.contains("edg/")) {
            browser = "Chrome";
        } else if (ua.contains("firefox/")) {
            browser = "Firefox";
        } else if (ua.contains("safari/") && !ua.contains("chrome/")) {
            browser = "Safari";
        } else if (ua.contains("curl")) {
            browser = "cURL CLI";
        } else if (ua.contains("postman")) {
            browser = "Postman";
        } else {
            browser = "Trình duyệt";
        }

        String os;
        if (ua.contains("android")) {
            os = "Android";
        } else if (ua.contains("iphone") || ua.contains("ipad")) {
            os = "iOS";
        } else if (ua.contains("windows")) {
            os = "Windows";
        } else if (ua.contains("mac os") || ua.contains("macintosh")) {
            os = "macOS";
        } else if (ua.contains("linux")) {
            os = "Linux";
        } else {
            os = "Hệ điều hành khác";
        }

        return browser + " trên " + os;
    }
}
