package com.example.MyProject.PRODUCT.service;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

/**
 * Lightweight in-memory Stale-While-Revalidate (SWR) cache for public storefront catalog reads.
 * - Fresh TTL (default 3 min): returns immediately from RAM with zero Neon DB round-trip.
 * - Stale TTL (default 30 min): still returns immediately from RAM while refreshing once in background,
 *   eliminating Neon Serverless auto-suspend wake-up latency without burning 24/7 DB compute quota.
 * - Hard-capped at 64 entries (< 2MB RAM) for safe operation inside Render Free 512MB containers.
 * - Immediately evicted on any product, category, brand, inventory, or order stock mutation.
 */
@Slf4j
@Component
public class CatalogReadCache {

    private static final int MAX_ENTRIES = 64;
    private static final long DEFAULT_FRESH_MS = Duration.ofMinutes(3).toMillis();
    private static final long DEFAULT_STALE_MS = Duration.ofMinutes(30).toMillis();

    private final long freshTtlMs;
    private final long staleTtlMs;
    private final ConcurrentHashMap<String, CacheEntry> store = new ConcurrentHashMap<>();
    private final ExecutorService refreshExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "catalog-swr-refresh");
        t.setDaemon(true);
        return t;
    });

    public CatalogReadCache() {
        this(DEFAULT_FRESH_MS, DEFAULT_STALE_MS);
    }

    public CatalogReadCache(long freshTtlMs, long staleTtlMs) {
        this.freshTtlMs = Math.max(100L, freshTtlMs);
        this.staleTtlMs = Math.max(this.freshTtlMs, staleTtlMs);
    }

    @SuppressWarnings("unchecked")
    public <T> T getOrLoad(String key, Supplier<T> loader) {
        if (key == null || loader == null) {
            return loader != null ? loader.get() : null;
        }
        long now = System.currentTimeMillis();
        CacheEntry entry = store.get(key);
        if (entry != null) {
            long age = now - entry.loadedAtMs;
            if (age <= freshTtlMs) {
                return (T) entry.value;
            }
            if (age <= staleTtlMs) {
                triggerBackgroundRefresh(key, entry, loader);
                return (T) entry.value;
            }
        }

        T fresh = loader.get();
        put(key, fresh);
        return fresh;
    }

    public void evictAll() {
        store.clear();
    }

    public int size() {
        return store.size();
    }

    private <T> void triggerBackgroundRefresh(String key, CacheEntry entry, Supplier<T> loader) {
        if (!entry.refreshing.compareAndSet(false, true)) {
            return;
        }
        refreshExecutor.submit(() -> {
            try {
                T refreshed = loader.get();
                put(key, refreshed);
            } catch (Exception ex) {
                log.debug("Background catalog SWR refresh skipped for key={}: {}", key, ex.getMessage());
            } finally {
                entry.refreshing.set(false);
            }
        });
    }

    private void put(String key, Object value) {
        if (value == null) {
            return;
        }
        if (store.size() >= MAX_ENTRIES && !store.containsKey(key)) {
            store.clear();
        }
        store.put(key, new CacheEntry(value, System.currentTimeMillis()));
    }

    @PreDestroy
    public void shutdown() {
        refreshExecutor.shutdownNow();
    }

    private static final class CacheEntry {
        final Object value;
        final long loadedAtMs;
        final AtomicBoolean refreshing = new AtomicBoolean(false);

        CacheEntry(Object value, long loadedAtMs) {
            this.value = value;
            this.loadedAtMs = loadedAtMs;
        }
    }
}
