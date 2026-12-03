package com.wms.module.identity.util;

import jakarta.servlet.http.HttpServletRequest;

public final class DeviceDetectorUtil {

    private DeviceDetectorUtil() {}

    public static String extractClientIp(HttpServletRequest request) {
        if (request == null) return "127.0.0.1";
        String cfIp = request.getHeader("CF-Connecting-IP");
        if (cfIp != null && !cfIp.isBlank() && !"unknown".equalsIgnoreCase(cfIp)) {
            return cfIp.trim();
        }
        String ip = request.getHeader("X-Forwarded-For");
        if (ip == null || ip.isBlank() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("X-Real-IP");
        }
        if (ip == null || ip.isBlank() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getRemoteAddr();
        }
        if (ip != null && ip.contains(",")) {
            ip = ip.split(",")[0].trim();
        }
        return (ip != null && !ip.isBlank()) ? ip : "127.0.0.1";
    }

    public static String extractDeviceFingerprint(HttpServletRequest request) {
        if (request == null) return "DFP_UNKNOWN";
        String dfp = request.getHeader("X-Device-Fingerprint");
        if (dfp == null || dfp.isBlank()) {
            dfp = request.getParameter("deviceFingerprint");
        }
        return (dfp != null && !dfp.isBlank()) ? dfp.trim() : "DFP_DEFAULT";
    }

    public static String resolveLocation(String ip) {
        if (ip == null || ip.isBlank() || "127.0.0.1".equals(ip) || "0:0:0:0:0:0:0:1".equals(ip) || ip.startsWith("172.")) {
            return "Mạng Nội Bộ / Localhost";
        }
        if (ip.startsWith("192.168.") || ip.startsWith("10.")) {
            return "Mạng Nội Bộ Doanh Nghiệp (LAN)";
        }
        return "Kết Nối Internet (" + ip + ")";
    }

    public static DeviceInfo detectDevice(HttpServletRequest request) {
        String ua = request != null ? request.getHeader("User-Agent") : "";
        if (ua == null || ua.isBlank()) {
            return new DeviceInfo("Trình Duyệt Web Tiêu Chuẩn", "DESKTOP");
        }

        String lowerUa = ua.toLowerCase();
        String os = "Hệ Điều Hành Khác";
        if (lowerUa.contains("windows nt 10.0") || lowerUa.contains("windows nt 11.0")) os = "Windows 11/10";
        else if (lowerUa.contains("mac os x")) os = "macOS";
        else if (lowerUa.contains("android")) os = "Android";
        else if (lowerUa.contains("iphone") || lowerUa.contains("ipad")) os = "iOS";
        else if (lowerUa.contains("linux")) os = "Linux";

        String browser = "Trình duyệt Web";
        if (lowerUa.contains("edg/")) browser = "Microsoft Edge";
        else if (lowerUa.contains("chrome/")) browser = "Google Chrome";
        else if (lowerUa.contains("safari/") && !lowerUa.contains("chrome")) browser = "Apple Safari";
        else if (lowerUa.contains("firefox/")) browser = "Mozilla Firefox";

        String deviceType = "DESKTOP";
        if (lowerUa.contains("mobile") || lowerUa.contains("android") || lowerUa.contains("iphone")) {
            deviceType = "MOBILE_PDA";
        } else if (lowerUa.contains("ipad") || lowerUa.contains("tablet")) {
            deviceType = "TABLET";
        }

        String deviceName = os + " (" + browser + ")";
        if ("MOBILE_PDA".equals(deviceType) && lowerUa.contains("android")) {
            deviceName = "PDA Scanner / Android (" + browser + ")";
        }

        return new DeviceInfo(deviceName, deviceType);
    }

    /**
     * Kiểm tra định dạng danh sách IPv4 hoặc CIDR phân tách bởi dấu phẩy (ví dụ: 192.168.1.0/24, 10.0.0.1).
     */
    public static String validateTrustedIps(String trustedIps) {
        if (trustedIps == null || trustedIps.isBlank()) {
            return trustedIps == null ? null : "";
        }
        String[] entries = trustedIps.split(",");
        java.util.List<String> normalized = new java.util.ArrayList<>();
        for (String raw : entries) {
            String token = raw.trim();
            if (token.isEmpty()) continue;
            if (!isValidIpv4OrCidr(token)) {
                throw new com.wms.common.exception.BusinessException(
                        com.wms.common.exception.ErrorCode.BAD_REQUEST,
                        "Định dạng IP/CIDR không hợp lệ: '" + token + "'. Ví dụ hợp lệ: 192.168.1.0/24 hoặc 10.0.0.1");
            }
            normalized.add(token);
        }
        return String.join(", ", normalized);
    }

    private static boolean isValidIpv4OrCidr(String token) {
        String[] parts = token.split("/", -1);
        if (parts.length > 2) return false;
        if (parts.length == 2) {
            try {
                int prefix = Integer.parseInt(parts[1]);
                if (prefix < 0 || prefix > 32) return false;
            } catch (NumberFormatException e) {
                return false;
            }
        }
        String[] octets = parts[0].split("\\.", -1);
        if (octets.length != 4) return false;
        for (String octet : octets) {
            if (octet.isEmpty() || octet.length() > 3) return false;
            try {
                int val = Integer.parseInt(octet);
                if (val < 0 || val > 255) return false;
            } catch (NumberFormatException e) {
                return false;
            }
        }
        return true;
    }

    public record DeviceInfo(String deviceName, String deviceType) {}
}
