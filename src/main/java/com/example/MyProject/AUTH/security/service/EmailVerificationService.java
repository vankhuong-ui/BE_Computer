package com.example.MyProject.AUTH.security.service;

import com.example.MyProject.AUTH.service.RedisOtpService;
import com.example.MyProject.common.BrevoEmailClient;
import com.example.MyProject.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;

@Service
@RequiredArgsConstructor
public class EmailVerificationService {

    public static final int MAX_OTP_VERIFY_ATTEMPTS = 5;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final RedisOtpService redisOtpService;
    private final BrevoEmailClient brevoEmailClient;

    public void sendOtp(String gmail) {
        String normalizedEmail = gmail != null ? gmail.trim().toLowerCase() : "";
        String otp = String.valueOf(100_000 + SECURE_RANDOM.nextInt(900_000));
        redisOtpService.saveOtp(normalizedEmail, otp);

        String subject = "[HK COMPUTER] Mã xác thực tài khoản";
        String textBody = "Mã xác nhận OTP của bạn là: " + otp + "\nMã có hiệu lực trong 5 phút. Tuyệt đối không chia sẻ mã này cho bất kỳ ai.";

        try {
            brevoEmailClient.sendTextEmail(normalizedEmail, subject, textBody);
        } catch (Exception e) {
            redisOtpService.deleteOtp(normalizedEmail);
            throw new RuntimeException("Không thể gửi email OTP qua Brevo: " + e.getMessage(), e);
        }
    }

    public boolean verifyOtp(String gmail, String otp) {
        if (gmail == null || gmail.isBlank() || otp == null || otp.isBlank()) {
            return false;
        }
        String normalizedEmail = gmail.trim().toLowerCase();
        String savedOtp = redisOtpService.getOtp(normalizedEmail);
        if (savedOtp == null) {
            return false;
        }

        boolean matched = MessageDigest.isEqual(
                savedOtp.getBytes(StandardCharsets.UTF_8),
                otp.trim().getBytes(StandardCharsets.UTF_8)
        );

        if (!matched) {
            long attempts = redisOtpService.incrementAttempts(normalizedEmail);
            if (attempts >= MAX_OTP_VERIFY_ATTEMPTS) {
                redisOtpService.deleteOtp(normalizedEmail);
                throw new BusinessException("Bạn đã nhập sai mã OTP quá " + MAX_OTP_VERIFY_ATTEMPTS + " lần. Mã đã bị hủy, vui lòng yêu cầu gửi lại mã mới.");
            }
            return false;
        }

        redisOtpService.deleteOtp(normalizedEmail);
        return true;
    }
}
