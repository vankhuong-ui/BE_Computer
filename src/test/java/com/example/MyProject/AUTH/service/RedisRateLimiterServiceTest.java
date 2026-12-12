package com.example.MyProject.AUTH.service;

import com.example.MyProject.AUTH.service.RedisRateLimiterService.RateLimitDecision;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class RedisRateLimiterServiceTest {

    @Test
    @SuppressWarnings("unchecked")
    void checkRequestFallsBackToInMemoryWindowAndTripsCircuitWhenRedisFails() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.increment(anyString())).thenThrow(new IllegalStateException("Redis connection refused"));

        RedisRateLimiterService limiter = new RedisRateLimiterService(redisTemplate);
        Duration window = Duration.ofMinutes(1);

        assertThat(limiter.checkRequest("chat:ip:test", 2, window)).isEqualTo(RateLimitDecision.ALLOWED);
        assertThat(limiter.checkRequest("chat:ip:test", 2, window)).isEqualTo(RateLimitDecision.ALLOWED);
        assertThat(limiter.checkRequest("chat:ip:test", 2, window)).isEqualTo(RateLimitDecision.LIMITED);

        // Circuit breaker should prevent repeated Redis timeouts on subsequent calls
        verify(valueOps, times(1)).increment(anyString());
    }

    @Test
    @SuppressWarnings("unchecked")
    void chatHistoryAndFocusedProductFallBackToInMemoryUpToSixTurnsWhenRedisFails() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.increment(anyString())).thenThrow(new IllegalStateException("Redis down"));

        RedisRateLimiterService limiter = new RedisRateLimiterService(redisTemplate);
        limiter.checkRequest("chat:ip:trip", 5, Duration.ofMinutes(1));

        for (int i = 1; i <= 7; i++) {
            limiter.appendChatExchange("sess-1", "Cau hoi " + i, "Tra loi " + i);
        }
        limiter.saveChatFocusedProduct("sess-1", 42L);

        var history = limiter.getChatHistory("sess-1");
        assertThat(history).hasSize(12); // 6 turns (user + assistant)
        assertThat(history.get(0)).contains("Cau hoi 2");
        assertThat(history.get(11)).contains("Tra loi 7");
        assertThat(limiter.getChatFocusedProduct("sess-1")).isEqualTo(42L);
    }
}
