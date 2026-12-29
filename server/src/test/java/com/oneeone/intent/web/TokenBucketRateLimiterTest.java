package com.oneeone.intent.web;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 令牌桶限流器测试：容量内可连续获取，桶空后拒绝，按速率补充后可再次获取。
 */
class TokenBucketRateLimiterTest {

    @Test
    void rejectsWhenBucketEmpty() {
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(2, 0);

        assertTrue(limiter.tryAcquire());
        assertTrue(limiter.tryAcquire());
        assertFalse(limiter.tryAcquire(), "容量耗尽后应拒绝");
    }

    @Test
    void refillsOverTime() throws InterruptedException {
        // 容量 2，每秒补充 1 个；先耗尽，等待超过 1 秒后应能再取一个。
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(2, 100);

        limiter.tryAcquire();
        limiter.tryAcquire();
        assertFalse(limiter.tryAcquire());

        Thread.sleep(30);
        assertTrue(limiter.tryAcquire(), "按速率补充后应能重新获取");
    }
}
