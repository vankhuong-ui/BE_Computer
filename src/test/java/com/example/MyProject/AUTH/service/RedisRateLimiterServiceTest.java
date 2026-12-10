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
}
