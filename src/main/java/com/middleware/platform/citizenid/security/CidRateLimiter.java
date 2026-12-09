package com.middleware.platform.citizenid.security;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.middleware.platform.common.error.ApplicationException;
import com.middleware.platform.common.error.ErrorCode;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Fixed-window counters for the anonymous enrollment endpoints (per IP, per
 * national number). In memory, like the bank-API {@code RateLimiter}: fine for
 * one instance; Cloudflare rate rules sit in front (spec §2.2).
 */
@Component
public class CidRateLimiter {

    private final Cache<String, AtomicInteger> hourly = window(Duration.ofHours(1));
    private final Cache<String, AtomicInteger> daily = window(Duration.ofDays(1));

    public void checkHourly(String key, int limit) {
        check(hourly, key, limit);
    }

    public void checkDaily(String key, int limit) {
        check(daily, key, limit);
    }

    private static void check(Cache<String, AtomicInteger> counters, String key, int limit) {
        int count = counters.get(key, k -> new AtomicInteger()).incrementAndGet();
        if (count > limit) {
            throw new ApplicationException(ErrorCode.QUOTA_EXCEEDED, "Too many requests. Please try again later.");
        }
    }

    /** The window starts at a key's first hit; counting does not extend it. */
    private static Cache<String, AtomicInteger> window(Duration length) {
        return Caffeine.newBuilder().expireAfterWrite(length).maximumSize(200_000).build();
    }
}
