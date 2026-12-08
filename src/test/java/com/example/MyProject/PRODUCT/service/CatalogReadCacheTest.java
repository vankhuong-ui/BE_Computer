package com.example.MyProject.PRODUCT.service;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class CatalogReadCacheTest {

    @Test
    void returnsCachedValueWhileFreshAndReloadsAfterEviction() {
        CatalogReadCache cache = new CatalogReadCache(10_000L, 60_000L);
        AtomicInteger dbCalls = new AtomicInteger();

        String first = cache.getOrLoad("categories:all", () -> "v" + dbCalls.incrementAndGet());
        String second = cache.getOrLoad("categories:all", () -> "v" + dbCalls.incrementAndGet());

        assertThat(first).isEqualTo("v1");
        assertThat(second).isEqualTo("v1");
        assertThat(dbCalls.get()).isEqualTo(1);

        cache.evictAll();
        String third = cache.getOrLoad("categories:all", () -> "v" + dbCalls.incrementAndGet());
        assertThat(third).isEqualTo("v2");
        assertThat(dbCalls.get()).isEqualTo(2);

        cache.shutdown();
    }

    @Test
    void servesStaleEntryImmediatelyAndRefreshesInBackground() throws InterruptedException {
        CatalogReadCache cache = new CatalogReadCache(100L, 10_000L);
        AtomicInteger dbCalls = new AtomicInteger();

        assertThat(cache.getOrLoad("catalog:default", () -> "snap-" + dbCalls.incrementAndGet()))
                .isEqualTo("snap-1");

        Thread.sleep(130L);

        // Stale window: returns snap-1 immediately while triggering async refresh
        String staleHit = cache.getOrLoad("catalog:default", () -> "snap-" + dbCalls.incrementAndGet());
        assertThat(staleHit).isEqualTo("snap-1");

        Thread.sleep(120L);
        String refreshed = cache.getOrLoad("catalog:default", () -> "snap-" + dbCalls.incrementAndGet());
        assertThat(refreshed).isEqualTo("snap-2");
        assertThat(dbCalls.get()).isEqualTo(2);

        cache.shutdown();
    }
}
