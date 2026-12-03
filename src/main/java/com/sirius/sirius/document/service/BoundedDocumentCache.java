package com.sirius.sirius.document.service;

import com.sirius.sirius.document.dto.GeneratedDocument;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

final class BoundedDocumentCache<K> {
    private static final class Entry<V> {
        final V value;
        final long expiresAtNanos;
        Entry(V value, long expiresAtNanos) { this.value = value; this.expiresAtNanos = expiresAtNanos; }
    }

    private final ConcurrentHashMap<K, Entry<GeneratedDocument>> map = new ConcurrentHashMap<>();
    private final ConcurrentLinkedQueue<K> order = new ConcurrentLinkedQueue<>();
    private final AtomicInteger size = new AtomicInteger();
    private final int maxSize;
    private final long ttlNanos;

    BoundedDocumentCache(int maxSize, Duration ttl) {
        this.maxSize = Math.max(1, maxSize);
        this.ttlNanos = ttl.toNanos();
    }

    GeneratedDocument get(K key, Supplier<GeneratedDocument> factory) {
        long now = System.nanoTime();
        Entry<GeneratedDocument> existing = map.get(key);
        if (existing != null && existing.expiresAtNanos > now) {
            return existing.value;
        }
        if (existing != null) {
            remove(key, existing);
        }

        GeneratedDocument created = factory.get(); // may throw; do not cache failures
        Entry<GeneratedDocument> entry = new Entry<>(created, System.nanoTime() + ttlNanos);
        Entry<GeneratedDocument> prev = map.put(key, entry);
        if (prev == null) {
            size.incrementAndGet();
            order.add(key);
        } else {
            // replaced expired entry; order already has key, cleanup lazily
        }
        evict(System.nanoTime());
        return created;
    }

    private void evict(long now) {
        // remove expired from head-ish by scanning limited number, and enforce max size
        for (int i = 0; i < 32; i++) {
            K k = order.peek();
            if (k == null) break;
            Entry<GeneratedDocument> e = map.get(k);
            if (e == null) { order.poll(); continue; }
            if (e.expiresAtNanos > now) break;
            if (map.remove(k, e)) { size.decrementAndGet(); order.poll(); } else { order.poll(); }
        }
        while (size.get() > maxSize) {
            K k = order.poll();
            if (k == null) break;
            Entry<GeneratedDocument> e = map.remove(k);
            if (e != null) size.decrementAndGet();
        }
    }

    private void remove(K key, Entry<GeneratedDocument> entry) {
        if (map.remove(key, entry)) {
            size.decrementAndGet();
        }
    }

    // for tests
    int size() { return size.get(); }
    boolean contains(K key) {
        Entry<GeneratedDocument> e = map.get(key);
        return e != null && e.expiresAtNanos > System.nanoTime();
    }
    void clear() { map.clear(); order.clear(); size.set(0); }
}
