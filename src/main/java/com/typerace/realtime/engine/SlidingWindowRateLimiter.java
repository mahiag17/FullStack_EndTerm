package com.typerace.realtime.engine;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Thread-safe sliding-window rate limiter (1-second window) for per-racer input batches.
 */
public class SlidingWindowRateLimiter {

    private final int maxRequestsPerSecond;
    private final Deque<Long> timestampsMs = new ArrayDeque<>();

    public SlidingWindowRateLimiter(int maxRequestsPerSecond) {
        this.maxRequestsPerSecond = maxRequestsPerSecond;
    }

    public synchronized boolean tryAcquire(long nowMs) {
        long cutoff = nowMs - 1000L;
        while (!timestampsMs.isEmpty() && timestampsMs.peekFirst() <= cutoff) {
            timestampsMs.pollFirst();
        }
        if (timestampsMs.size() >= maxRequestsPerSecond) {
            return false;
        }
        timestampsMs.addLast(nowMs);
        return true;
    }
}
