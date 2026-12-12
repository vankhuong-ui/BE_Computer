package com.example.MyProject.AUTH.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Redis-backed fixed-window rate limiter and short chatbot conversation history store.
 * When Redis is unreachable on free-tier hosting, falls back to bounded in-memory stores
 * with a short circuit-breaker so chatbot & auth endpoints never stall or lose context.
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

    private static final int MAX_CHAT_HISTORY_TURNS = 12; // 6 user + 6 assistant messages
    private static final Duration CHAT_HISTORY_TTL = Duration.ofMinutes(20);
    private static final long REDIS_CIRCUIT_OPEN_MS = 60_000L;
    private static final int MAX_LOCAL_BUCKETS = 4096;
    private static final int MAX_LOCAL_CHAT_SESSIONS = 1024;

    private final StringRedisTemplate redisTemplate;
    private final AtomicLong redisUnavailableUntilMs = new AtomicLong(0L);
    private final ConcurrentHashMap<String, LocalWindowBucket> localBuckets = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, LocalChatHistory> localChatHistories = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, LocalFocusedProduct> localFocusedProducts = new ConcurrentHashMap<>();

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
        if (sessionKey == null || sessionKey.isBlank()) {
            return Collections.emptyList();
        }
        String normalizedKey = sessionKey.trim();
        if (isRedisCircuitOpen()) {
            return getLocalChatHistory(normalizedKey);
        }
        try {
            String key = "chat:hist:" + normalizedKey;
            List<String> items = redisTemplate.opsForList().range(key, 0, -1);
            return items != null ? items : Collections.emptyList();
        } catch (Exception e) {
            tripRedisCircuit(false, e.getMessage());
            return getLocalChatHistory(normalizedKey);
        }
    }

    public void appendChatExchange(String sessionKey, String userMsg, String assistantMsg) {
        if (sessionKey == null || sessionKey.isBlank() || userMsg == null || assistantMsg == null) {
            return;
        }
        String normalizedKey = sessionKey.trim();
        String compactUser = "Khách: " + truncate(userMsg.replaceAll("\\s+", " ").trim(), 180);
        String compactAssistant = "HK: " + truncate(assistantMsg.replaceAll("\\s+", " ").trim(), 220);

        if (isRedisCircuitOpen()) {
            appendLocalChatExchange(normalizedKey, compactUser, compactAssistant);
            return;
        }
        try {
            String key = "chat:hist:" + normalizedKey;
            redisTemplate.opsForList().rightPushAll(key, compactUser, compactAssistant);
            Long size = redisTemplate.opsForList().size(key);
            if (size != null && size > MAX_CHAT_HISTORY_TURNS) {
                redisTemplate.opsForList().trim(key, size - MAX_CHAT_HISTORY_TURNS, -1);
            }
            redisTemplate.expire(key, CHAT_HISTORY_TTL);
        } catch (Exception e) {
            tripRedisCircuit(false, e.getMessage());
            appendLocalChatExchange(normalizedKey, compactUser, compactAssistant);
        }
    }

    public void saveChatFocusedProduct(String sessionKey, Long productId) {
        if (sessionKey == null || sessionKey.isBlank() || productId == null || productId <= 0) {
            return;
        }
        String normalizedKey = sessionKey.trim();
        if (isRedisCircuitOpen()) {
            saveLocalFocusedProduct(normalizedKey, productId);
            return;
        }
        try {
            String key = "chat:prod:" + normalizedKey;
            redisTemplate.opsForValue().set(key, String.valueOf(productId), CHAT_HISTORY_TTL);
        } catch (Exception e) {
            tripRedisCircuit(false, e.getMessage());
            saveLocalFocusedProduct(normalizedKey, productId);
        }
    }

    public Long getChatFocusedProduct(String sessionKey) {
        if (sessionKey == null || sessionKey.isBlank()) {
            return null;
        }
        String normalizedKey = sessionKey.trim();
        if (isRedisCircuitOpen()) {
            return getLocalFocusedProduct(normalizedKey);
        }
        try {
            String raw = redisTemplate.opsForValue().get("chat:prod:" + normalizedKey);
            if (raw == null || raw.isBlank()) {
                return null;
            }
            long id = Long.parseLong(raw.trim());
            return id > 0 ? id : null;
        } catch (Exception e) {
            tripRedisCircuit(false, e.getMessage());
            return getLocalFocusedProduct(normalizedKey);
        }
    }

    private List<String> getLocalChatHistory(String sessionKey) {
        LocalChatHistory entry = localChatHistories.get(sessionKey);
        long now = System.currentTimeMillis();
        if (entry == null || entry.expiresAtMs <= now) {
            if (entry != null) {
                localChatHistories.remove(sessionKey, entry);
            }
            return Collections.emptyList();
        }
        synchronized (entry) {
            return new ArrayList<>(entry.messages);
        }
    }

    private void appendLocalChatExchange(String sessionKey, String compactUser, String compactAssistant) {
        long now = System.currentTimeMillis();
        long expiresAt = now + CHAT_HISTORY_TTL.toMillis();
        if (localChatHistories.size() >= MAX_LOCAL_CHAT_SESSIONS) {
            localChatHistories.entrySet().removeIf(e -> e.getValue().expiresAtMs <= now);
            if (localChatHistories.size() >= MAX_LOCAL_CHAT_SESSIONS) {
                localChatHistories.clear();
            }
        }
        LocalChatHistory entry = localChatHistories.compute(sessionKey, (k, existing) -> {
            if (existing == null || existing.expiresAtMs <= now) {
                return new LocalChatHistory(expiresAt);
            }
            existing.expiresAtMs = expiresAt;
            return existing;
        });
        synchronized (entry) {
            entry.messages.addLast(compactUser);
            entry.messages.addLast(compactAssistant);
            while (entry.messages.size() > MAX_CHAT_HISTORY_TURNS) {
                entry.messages.removeFirst();
            }
        }
    }

    private void saveLocalFocusedProduct(String sessionKey, Long productId) {
        long now = System.currentTimeMillis();
        long expiresAt = now + CHAT_HISTORY_TTL.toMillis();
        if (localFocusedProducts.size() >= MAX_LOCAL_CHAT_SESSIONS) {
            localFocusedProducts.entrySet().removeIf(e -> e.getValue().expiresAtMs <= now);
            if (localFocusedProducts.size() >= MAX_LOCAL_CHAT_SESSIONS) {
                localFocusedProducts.clear();
            }
        }
        localFocusedProducts.put(sessionKey, new LocalFocusedProduct(productId, expiresAt));
    }

    private Long getLocalFocusedProduct(String sessionKey) {
        LocalFocusedProduct entry = localFocusedProducts.get(sessionKey);
        long now = System.currentTimeMillis();
        if (entry == null || entry.expiresAtMs <= now) {
            if (entry != null) {
                localFocusedProducts.remove(sessionKey, entry);
            }
            return null;
        }
        return entry.productId;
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

    private static final class LocalChatHistory {
        volatile long expiresAtMs;
        final Deque<String> messages = new ArrayDeque<>();

        LocalChatHistory(long expiresAtMs) {
            this.expiresAtMs = expiresAtMs;
        }
    }

    private static final class LocalFocusedProduct {
        final Long productId;
        final long expiresAtMs;

        LocalFocusedProduct(Long productId, long expiresAtMs) {
            this.productId = productId;
            this.expiresAtMs = expiresAtMs;
        }
    }
}
