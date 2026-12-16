package com.oneeone.intent.web;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 令牌桶限流器测试：容量内可连续获取，桶空后拒绝，按速率补充后可再次获取。
 */
class TokenBucketRateLimiterTest {

    @Test
    void rejectsWhenBucketEmpty() {
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(2, 0.01);

        assertTrue(limiter.tryAcquire());
        assertTrue(limiter.tryAcquire());
        assertFalse(limiter.tryAcquire(), "容量耗尽后应拒绝");
    }

    @Test
    void rejectionIncludesRetryDelay() {
        var limiter = new TokenBucketRateLimiter(1, 0.25);
        limiter.acquire();
        var exception = assertThrows(RateLimitExceededException.class, limiter::acquire);
        var response = new GlobalExceptionHandler().rateLimited(exception);
        assertEquals(429, response.getStatusCode().value());
        assertEquals("4", response.getHeaders().getFirst("Retry-After"));
    }

    @Test
    void refillsOverTime() throws InterruptedException {
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(2, 100);

        limiter.tryAcquire();
        limiter.tryAcquire();
        assertFalse(limiter.tryAcquire());

        Thread.sleep(30);
        assertTrue(limiter.tryAcquire(), "按速率补充后应能重新获取");
    }
}
