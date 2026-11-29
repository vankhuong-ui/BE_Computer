package com.example.MyProject.AUTH.service.impl;

import com.example.MyProject.AUTH.service.RedisOtpService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class RedisOtpServiceImpl implements RedisOtpService {

    private static final Duration OTP_TTL = Duration.ofMinutes(5);

    private final StringRedisTemplate redisTemplate;

    private String normalizeEmail(String gmail) {
        return gmail == null ? "" : gmail.trim().toLowerCase(Locale.ROOT);
    }

    private String getOtpKey(String gmail) {
        return "otp:" + normalizeEmail(gmail);
    }

    private String getAttemptKey(String gmail) {
        return "otp:attempts:" + normalizeEmail(gmail);
    }

    @Override
    public void saveOtp(String gmail, String otp) {
        String norm = normalizeEmail(gmail);
        redisTemplate.opsForValue().set("otp:" + norm, otp, OTP_TTL);
        redisTemplate.delete("otp:attempts:" + norm);
    }

    @Override
    public String getOtp(String gmail) {
        return redisTemplate.opsForValue().get(getOtpKey(gmail));
    }

    @Override
    public void deleteOtp(String gmail) {
        String norm = normalizeEmail(gmail);
        redisTemplate.delete("otp:" + norm);
        redisTemplate.delete("otp:attempts:" + norm);
    }

    @Override
    public long incrementAttempts(String gmail) {
        String key = getAttemptKey(gmail);
        Long attempts = redisTemplate.opsForValue().increment(key);
        if (attempts != null && attempts == 1L) {
            redisTemplate.expire(key, OTP_TTL);
        }
        return attempts != null ? attempts : 1L;
    }
}
