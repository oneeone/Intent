package com.oneeone.intent.web;

/**
 * 限流异常：请求超过令牌桶容量时抛出，由全局异常处理器映射为 {@code RATE_LIMITED}。
 */
public class RateLimitExceededException extends RuntimeException {
    public RateLimitExceededException(String message) {
        super(message);
    }
}
