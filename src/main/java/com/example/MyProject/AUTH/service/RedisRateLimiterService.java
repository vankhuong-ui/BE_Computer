package com.example.MyProject.AUTH.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Redis-backed fixed-window rate limiter and short chatbot conversation history store.
 * When Redis is unreachable on free-tier hosting, falls back to a bounded in-memory fixed-window
 * limiter with a short circuit-breaker so chatbot & auth endpoints never stall or fail closed.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RedisRateLimiterService {

    public enum RateLimitDecision {
        ALLOWED,
        LIMITED,
        UNAVAILABLE
    }

    private static final int MAX_CHAT_HISTORY_TURNS = 6; // 3 user + 3 assistant messages
    private static final Duration CHAT_HISTORY_TTL = Duration.ofMinutes(15);
    private static final long REDIS_CIRCUIT_OPEN_MS = 60_000L;
    private static final int MAX_LOCAL_BUCKETS = 4096;

    private final StringRedisTemplate redisTemplate;
    private final AtomicLong redisUnavailableUntilMs = new AtomicLong(0L);
    private final ConcurrentHashMap<String, LocalWindowBucket> localBuckets = new ConcurrentHashMap<>();

    public boolean allowRequest(String bucketKey, int maxRequests, Duration window) {
        return checkRequest(bucketKey, maxRequests, window) != RateLimitDecision.LIMITED;
    }

    public boolean allowRequestFailClosed(String bucketKey, int maxRequests, Duration window) {
        return checkRequestStrictRedis(bucketKey, maxRequests, window, true) == RateLimitDecision.ALLOWED;
    }

    public RateLimitDecision checkRequest(String bucketKey, int maxRequests, Duration window) {
        if (bucketKey == null || bucketKey.isBlank() || maxRequests <= 0
                || window == null || window.isNegative() || window.isZero()) {
            return RateLimitDecision.UNAVAILABLE;
        }
        if (isRedisCircuitOpen()) {
            return checkLocalFixedWindow(bucketKey.trim(), maxRequests, window);
        }
        RateLimitDecision redisDecision = checkRequestStrictRedis(bucketKey, maxRequests, window, true);
        if (redisDecision == RateLimitDecision.UNAVAILABLE) {
            return checkLocalFixedWindow(bucketKey.trim(), maxRequests, window);
        }
        return redisDecision;
    }

    private RateLimitDecision checkRequestStrictRedis(
            String bucketKey, int maxRequests, Duration window, boolean logUnavailableAsWarning) {
        if (bucketKey == null || bucketKey.isBlank() || maxRequests <= 0
                || window == null || window.isNegative() || window.isZero()) {
            return RateLimitDecision.UNAVAILABLE;
        }
        try {
            String key = "rl:" + bucketKey.trim();
            Long count = redisTemplate.opsForValue().increment(key);
            if (count != null && count == 1L) {
                redisTemplate.expire(key, window);
            }
            if (count == null) {
                return RateLimitDecision.UNAVAILABLE;
            }
            redisUnavailableUntilMs.set(0L);
            return count <= maxRequests ? RateLimitDecision.ALLOWED : RateLimitDecision.LIMITED;
        } catch (Exception e) {
            tripRedisCircuit(logUnavailableAsWarning, e.getMessage());
            return RateLimitDecision.UNAVAILABLE;
        }
    }

    private RateLimitDecision checkLocalFixedWindow(String key, int maxRequests, Duration window) {
        long now = System.currentTimeMillis();
        long windowMs = Math.max(1_000L, window.toMillis());
        if (localBuckets.size() >= MAX_LOCAL_BUCKETS) {
            localBuckets.entrySet().removeIf(entry -> entry.getValue().expiresAtMs <= now);
            if (localBuckets.size() >= MAX_LOCAL_BUCKETS) {
                localBuckets.clear();
            }
        }
        LocalWindowBucket bucket = localBuckets.compute(key, (k, existing) -> {
            if (existing == null || existing.expiresAtMs <= now) {
                return new LocalWindowBucket(now + windowMs, new AtomicInteger(1));
            }
            existing.count.incrementAndGet();
            return existing;
        });
        return bucket.count.get() <= maxRequests ? RateLimitDecision.ALLOWED : RateLimitDecision.LIMITED;
    }

    private boolean isRedisCircuitOpen() {
        return System.currentTimeMillis() < redisUnavailableUntilMs.get();
    }

    private void tripRedisCircuit(boolean warn, String detail) {
        long openUntil = System.currentTimeMillis() + REDIS_CIRCUIT_OPEN_MS;
        long previous = redisUnavailableUntilMs.getAndSet(openUntil);
        if (System.currentTimeMillis() >= previous) {
            if (warn) {
                log.warn("Redis unavailable ({}); using in-memory rate-limit fallback for {}s",
                        detail, REDIS_CIRCUIT_OPEN_MS / 1000L);
            } else {
                log.debug("Redis unavailable ({}); circuit open for {}s", detail, REDIS_CIRCUIT_OPEN_MS / 1000L);
            }
        }
    }

    public List<String> getChatHistory(String sessionKey) {
        if (sessionKey == null || sessionKey.isBlank() || isRedisCircuitOpen()) {
            return Collections.emptyList();
        }
        try {
            String key = "chat:hist:" + sessionKey.trim();
            List<String> items = redisTemplate.opsForList().range(key, 0, -1);
            return items != null ? items : Collections.emptyList();
        } catch (Exception e) {
            tripRedisCircuit(false, e.getMessage());
            return Collections.emptyList();
        }
    }

    public void appendChatExchange(String sessionKey, String userMsg, String assistantMsg) {
        if (sessionKey == null || sessionKey.isBlank() || userMsg == null || assistantMsg == null || isRedisCircuitOpen()) {
            return;
        }
        try {
            String key = "chat:hist:" + sessionKey.trim();
            String compactUser = "Khách: " + truncate(userMsg.replaceAll("\\s+", " ").trim(), 180);
            String compactAssistant = "HK: " + truncate(assistantMsg.replaceAll("\\s+", " ").trim(), 220);
            redisTemplate.opsForList().rightPushAll(key, compactUser, compactAssistant);
            Long size = redisTemplate.opsForList().size(key);
            if (size != null && size > MAX_CHAT_HISTORY_TURNS) {
                redisTemplate.opsForList().trim(key, size - MAX_CHAT_HISTORY_TURNS, -1);
            }
            redisTemplate.expire(key, CHAT_HISTORY_TTL);
        } catch (Exception e) {
            tripRedisCircuit(false, e.getMessage());
        }
    }

    public void saveChatFocusedProduct(String sessionKey, Long productId) {
        if (sessionKey == null || sessionKey.isBlank() || productId == null || productId <= 0 || isRedisCircuitOpen()) {
            return;
        }
        try {
            String key = "chat:prod:" + sessionKey.trim();
            redisTemplate.opsForValue().set(key, String.valueOf(productId), CHAT_HISTORY_TTL);
        } catch (Exception e) {
            tripRedisCircuit(false, e.getMessage());
        }
    }

    public Long getChatFocusedProduct(String sessionKey) {
        if (sessionKey == null || sessionKey.isBlank() || isRedisCircuitOpen()) {
            return null;
        }
        try {
            String raw = redisTemplate.opsForValue().get("chat:prod:" + sessionKey.trim());
            if (raw == null || raw.isBlank()) {
                return null;
            }
            long id = Long.parseLong(raw.trim());
            return id > 0 ? id : null;
        } catch (Exception e) {
            tripRedisCircuit(false, e.getMessage());
            return null;
        }
    }

    private String truncate(String text, int maxLen) {
        return text.length() <= maxLen ? text : text.substring(0, maxLen) + "...";
    }

    private static final class LocalWindowBucket {
        final long expiresAtMs;
        final AtomicInteger count;

        LocalWindowBucket(long expiresAtMs, AtomicInteger count) {
            this.expiresAtMs = expiresAtMs;
            this.count = count;
        }
    }
}
