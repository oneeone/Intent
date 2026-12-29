package com.oneeone.intent.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 令牌桶限流器：为模型接口提供进程内限流，保护下游模型不被突发请求压垮。
 *
 * <p>桶以固定速率补充令牌，容量封顶；每次调用消耗一个令牌，桶空时拒绝请求，
 * 由上层映射为 {@code RATE_LIMITED}。实现刻意保持单线程串行（synchronized），
 * 竞态窗口小、语义清晰，足够应对当前 Mock 阶段的并发量。
 */
@Component
public class TokenBucketRateLimiter {
    private final double capacity;
    private final double refillPerSecond;

    private double tokens;
    private long lastRefillNanos;

    public TokenBucketRateLimiter(
            @Value("${intent.rate-limit.capacity:10}") double capacity,
            @Value("${intent.rate-limit.refill-per-second:2}") double refillPerSecond
    ) {
        this.capacity = capacity;
        this.refillPerSecond = refillPerSecond;
        this.tokens = capacity;
        this.lastRefillNanos = System.nanoTime();
    }

    /** 尝试获取一个令牌；获取成功返回 {@code true}，桶空则返回 {@code false}。 */
    public synchronized boolean tryAcquire() {
        refill();
        if (tokens >= 1.0) {
            tokens -= 1.0;
            return true;
        }
        return false;
    }

    private void refill() {
        long now = System.nanoTime();
        double elapsedSeconds = (now - lastRefillNanos) / 1_000_000_000.0;
        tokens = Math.min(capacity, tokens + elapsedSeconds * refillPerSecond);
        lastRefillNanos = now;
    }
}
