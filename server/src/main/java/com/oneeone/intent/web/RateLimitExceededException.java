package com.oneeone.intent.web;

/**
 * 限流异常：请求超过令牌桶容量时抛出，由全局异常处理器映射为 {@code RATE_LIMITED}。
 */
public class RateLimitExceededException extends RuntimeException {
    private final long retryAfterSeconds;

    public RateLimitExceededException(long retryAfterSeconds) {
        super("请求过于频繁，请按 Retry-After 重试");
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public long retryAfterSeconds() {
        return retryAfterSeconds;
    }
}
