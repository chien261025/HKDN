package com.wms.module.identity.service;

import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class OtpService {

    private static final long OTP_VALID_SECONDS = 180; // 3 phút
    private static final int MAX_VERIFY_ATTEMPTS = 5;

    private static class OtpEntry {
        String code;
        Instant expiresAt;
        int failedAttempts;

        OtpEntry(String code, Instant expiresAt) {
            this.code = code;
            this.expiresAt = expiresAt;
            this.failedAttempts = 0;
        }
    }

    private final Map<String, OtpEntry> otpStorage = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();

    public String generateOtp(String key) {
        if (key == null) return null;
        String cleanKey = key.trim().toLowerCase();
        String code = String.format("%06d", random.nextInt(1_000_000));
        otpStorage.put(cleanKey, new OtpEntry(code, Instant.now().plusSeconds(OTP_VALID_SECONDS)));
        return code;
    }

    public boolean checkOtp(String key, String inputCode) {
        if (key == null || inputCode == null) return false;
        String cleanKey = key.trim().toLowerCase();
        OtpEntry entry = otpStorage.get(cleanKey);

        if (entry == null) return false;
        if (Instant.now().isAfter(entry.expiresAt)) {
            otpStorage.remove(cleanKey);
            return false;
        }

        if (entry.code.equals(inputCode.trim())) {
            return true;
        }
        entry.failedAttempts++;
        if (entry.failedAttempts >= MAX_VERIFY_ATTEMPTS) {
            otpStorage.remove(cleanKey);
        }
        return false;
    }

    public boolean verifyAndConsumeOtp(String key, String inputCode) {
        boolean isValid = checkOtp(key, inputCode);
        if (isValid) {
            otpStorage.remove(key.trim().toLowerCase());
        }
        return isValid;
    }
}
