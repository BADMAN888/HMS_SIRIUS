package com.sirius.sirius.document.service;

import com.sirius.sirius.document.dto.GeneratedDocument;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.*;

class BoundedDocumentCacheTest {

    @Test
    void cachesAndReturnsSameResult() {
        BoundedDocumentCache<String> cache = new BoundedDocumentCache<>(2, Duration.ofMinutes(5));
        AtomicInteger calls = new AtomicInteger();
        GeneratedDocument a = cache.get("k", () -> doc(calls.incrementAndGet()));
        GeneratedDocument b = cache.get("k", () -> doc(calls.incrementAndGet()));
        assertThat(a).isSameAs(b);
        assertThat(calls.get()).isEqualTo(1);
    }

    @Test
    void changedKeyProducesNewResult() {
        BoundedDocumentCache<String> cache = new BoundedDocumentCache<>(2, Duration.ofMinutes(5));
        AtomicInteger calls = new AtomicInteger();
        GeneratedDocument a = cache.get("k1", () -> doc(calls.incrementAndGet()));
        GeneratedDocument b = cache.get("k2", () -> doc(calls.incrementAndGet()));
        assertThat(a).isNotSameAs(b);
        assertThat(calls.get()).isEqualTo(2);
    }

    @Test
    void enforcesMaxSize() {
        BoundedDocumentCache<String> cache = new BoundedDocumentCache<>(2, Duration.ofMinutes(5));
        cache.get("a", () -> doc(1));
        cache.get("b", () -> doc(2));
        cache.get("c", () -> doc(3));
        assertThat(cache.size()).isLessThanOrEqualTo(2);
    }

    @Test
    void expiresEntriesAfterTtl() throws Exception {
        BoundedDocumentCache<String> cache = new BoundedDocumentCache<>(2, Duration.ofMillis(20));
        cache.get("a", () -> doc(1));
        Thread.sleep(40);
        assertThat(cache.contains("a")).isFalse();
        assertThat(cache.size()).isZero();
    }

    @Test
    void concurrentDistinctInsertionsNeverExceedLimit() throws Exception {
        int limit = 4;
        BoundedDocumentCache<Integer> cache = new BoundedDocumentCache<>(limit, Duration.ofMinutes(5));
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            var futures = pool.invokeAll(java.util.stream.IntStream.range(0, 80)
                    .<Callable<GeneratedDocument>>mapToObj(key -> () -> cache.get(key, () -> doc(key)))
                    .toList());
            for (var future : futures) assertThat(future.get(5, TimeUnit.SECONDS)).isNotNull();
            assertThat(cache.size()).isLessThanOrEqualTo(limit);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void doesNotCacheFailures() {
        BoundedDocumentCache<String> cache = new BoundedDocumentCache<>(2, Duration.ofMinutes(5));
        AtomicInteger calls = new AtomicInteger();
        assertThatThrownBy(() -> cache.get("k", () -> { calls.incrementAndGet(); throw new RuntimeException("boom"); }))
                .isInstanceOf(RuntimeException.class);
        GeneratedDocument ok = cache.get("k", () -> doc(calls.incrementAndGet()));
        assertThat(ok).isNotNull();
        assertThat(calls.get()).isEqualTo(2);
    }

    @Test
    void parallelRequestsDoNotCorruptCache() throws Exception {
        BoundedDocumentCache<String> cache = new BoundedDocumentCache<>(4, Duration.ofMinutes(5));
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            AtomicInteger factoryCalls = new AtomicInteger();
            Callable<GeneratedDocument> task = () -> cache.get("same", () -> {
                factoryCalls.incrementAndGet();
                sleep(10);
                return doc(1);
            });
            var futures = pool.invokeAll(java.util.Collections.nCopies(20, task));
            GeneratedDocument first = futures.get(0).get(5, TimeUnit.SECONDS);
            for (var f : futures) assertThat(f.get(5, TimeUnit.SECONDS).content()).isEqualTo(first.content());
            assertThat(cache.size()).isLessThanOrEqualTo(4);
        } finally {
            pool.shutdownNow();
        }
    }

    private static GeneratedDocument doc(int n) {
        return new GeneratedDocument(("d" + n).getBytes(), "application/pdf", "f" + n + ".pdf");
    }

    private static void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}
