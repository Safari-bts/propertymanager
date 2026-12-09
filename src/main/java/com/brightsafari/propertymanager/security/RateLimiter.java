package com.brightsafari.propertymanager.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.stereotype.Component;

/**
 * Counts recent events per key (an email, an IP address, a landlord) in a sliding time window, to slow down
 * password guessing and abuse. Kept in memory: the app runs as one instance, and a restart only forgets counts.
 */
@Component
public class RateLimiter {

    private static final Duration FORGET_AFTER = Duration.ofHours(24);

    private final ConcurrentHashMap<String, Deque<Instant>> events = new ConcurrentHashMap<>();
    private final AtomicInteger sinceCleanup = new AtomicInteger();
    private final Clock clock;

    public RateLimiter(Clock clock) {
        this.clock = clock;
    }

    /** Records an event for the key if fewer than {@code max} happened within {@code window}; true if recorded. */
    public boolean tryAcquire(String key, int max, Duration window) {
        Instant now = clock.instant();
        Deque<Instant> q = events.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (q) {
            prune(q, now.minus(window));
            if (q.size() >= max) {
                return false;
            }
            q.addLast(now);
        }
        tidy(now);
        return true;
    }

    /** Records an event without checking a limit (e.g. a failed sign-in). */
    public void record(String key) {
        Instant now = clock.instant();
        Deque<Instant> q = events.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (q) {
            q.addLast(now);
            while (q.size() > 1000) {
                q.removeFirst();
            }
        }
        tidy(now);
    }

    /** True if at least {@code max} events happened for the key within {@code window}. */
    public boolean isOver(String key, int max, Duration window) {
        Deque<Instant> q = events.get(key);
        if (q == null) {
            return false;
        }
        Instant since = clock.instant().minus(window);
        synchronized (q) {
            return q.stream().filter(t -> t.isAfter(since)).count() >= max;
        }
    }

    public void clear(String key) {
        events.remove(key);
    }

    /** For tests. */
    public void clearAll() {
        events.clear();
    }

    private static void prune(Deque<Instant> q, Instant before) {
        while (!q.isEmpty() && !q.peekFirst().isAfter(before)) {
            q.removeFirst();
        }
    }

    /** Every few hundred events, drops keys with nothing in the last day so memory stays small. */
    private void tidy(Instant now) {
        if (sinceCleanup.incrementAndGet() < 500) {
            return;
        }
        sinceCleanup.set(0);
        Instant old = now.minus(FORGET_AFTER);
        events.entrySet().removeIf(e -> {
            synchronized (e.getValue()) {
                prune(e.getValue(), old);
                return e.getValue().isEmpty();
            }
        });
    }
}
