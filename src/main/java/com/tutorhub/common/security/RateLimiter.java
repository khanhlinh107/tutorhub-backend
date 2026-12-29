package com.tutorhub.common.security;

import com.tutorhub.common.exception.ApiException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Fixed-window limiter kept in memory. Enough for one instance; use a shared store when scaling out. */
@Component
public class RateLimiter {

    private static final int CLEANUP_THRESHOLD = 10_000;

    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    public void acquire(String key, int limit, Duration period) {
        long now = System.nanoTime();
        if (windows.size() > CLEANUP_THRESHOLD) {
            windows.values().removeIf(w -> now - w.endsAt >= 0);
        }
        Window window = windows.compute(key, (k, current) -> current == null || now - current.endsAt >= 0
                ? new Window(now + period.toNanos(), 1)
                : new Window(current.endsAt, current.count + 1));
        if (window.count > limit) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS", "Too many attempts, try again later");
        }
    }

    public void reset(String key) {
        windows.remove(key);
    }

    private record Window(long endsAt, int count) {
    }
}
