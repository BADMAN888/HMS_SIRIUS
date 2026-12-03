package com.sirius.sirius.document.service;

import com.sirius.sirius.document.dto.GeneratedDocument;

import java.time.Duration;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/** A small, synchronized LRU cache for generated documents. */
final class BoundedDocumentCache<K> {
    private record Entry(GeneratedDocument value, long expiresAtNanos) {}

    private final Map<K, Entry> entries = new LinkedHashMap<>(16, 0.75f, true);
    private final int maxSize;
    private final long ttlNanos;

    BoundedDocumentCache(int maxSize, Duration ttl) {
        if (maxSize < 1) throw new IllegalArgumentException("maxSize must be positive");
        Objects.requireNonNull(ttl, "ttl");
        if (ttl.isZero() || ttl.isNegative()) throw new IllegalArgumentException("ttl must be positive");
        this.maxSize = maxSize;
        this.ttlNanos = ttl.toNanos();
    }

    GeneratedDocument get(K key, Supplier<GeneratedDocument> factory) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(factory, "factory");
        GeneratedDocument hit = getIfPresent(key, System.nanoTime());
        if (hit != null) return hit;

        // Generate outside the cache lock so unrelated document requests can proceed.
        GeneratedDocument created = Objects.requireNonNull(factory.get(), "factory result");
        synchronized (this) {
            long now = System.nanoTime();
            Entry current = entries.get(key);
            if (current != null && current.expiresAtNanos() > now) return current.value();
            entries.put(key, new Entry(created, now + ttlNanos));
            evictExpired(now);
            while (entries.size() > maxSize) {
                Iterator<K> eldest = entries.keySet().iterator();
                eldest.next();
                eldest.remove();
            }
            return created;
        }
    }

    private synchronized GeneratedDocument getIfPresent(K key, long now) {
        Entry entry = entries.get(key);
        if (entry == null) return null;
        if (entry.expiresAtNanos() <= now) {
            entries.remove(key);
            return null;
        }
        return entry.value();
    }

    private void evictExpired(long now) {
        entries.values().removeIf(entry -> entry.expiresAtNanos() <= now);
    }

    synchronized int size() {
        evictExpired(System.nanoTime());
        return entries.size();
    }

    synchronized boolean contains(K key) {
        Entry entry = entries.get(key);
        if (entry == null) return false;
        if (entry.expiresAtNanos() <= System.nanoTime()) {
            entries.remove(key);
            return false;
        }
        return true;
    }

    synchronized void clear() {
        entries.clear();
    }
}
