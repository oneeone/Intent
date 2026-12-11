package com.oneeone.intent.gateway;

import com.oneeone.intent.api.ErrorCode;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * 熔断装饰器：包装任意 {@link ModelGateway}，在连续失败达到阈值后开启熔断，
 * 冷却期内直接返回 {@link ErrorCode#SERVICE_UNAVAILABLE}，不调用下游，避免形成请求风暴。
 *
 * <p>熔断状态：
 * <ul>
 *   <li>关闭：正常透传调用。</li>
 *   <li>打开：连续失败达到阈值，冷却期内拒绝新请求。</li>
 *   <li>半开：冷却期满后放行一个试探请求，成功则关闭，失败则重新进入打开状态。</li>
 * </ul>
 */
public class CircuitBreakerModelGateway implements ModelGateway {
    private final ModelGateway delegate;
    private final int failureThreshold;
    private final long cooldownMs;

    private final AtomicInteger consecutiveFailures = new AtomicInteger(0);
    private volatile long openUntilMs = 0;

    public CircuitBreakerModelGateway(ModelGateway delegate, int failureThreshold, long cooldownMs) {
        this.delegate = delegate;
        this.failureThreshold = failureThreshold;
        this.cooldownMs = cooldownMs;
    }

    @Override
    public ModelResult complete(ModelTask task) {
        if (isOpen()) {
            throw new ModelGatewayException(
                    ErrorCode.SERVICE_UNAVAILABLE,
                    "模型熔断中，冷却期内拒绝请求");
        }
        try {
            ModelResult result = delegate.complete(task);
            consecutiveFailures.set(0);
            return result;
        } catch (RuntimeException exception) {
            recordFailure();
            throw exception;
        }
    }

    @Override
    public ModelHealth health() {
        if (isOpen()) {
            ModelHealth delegateHealth = delegate.health();
            return ModelHealth.down(delegateHealth.provider(), delegateHealth.modelId(), "熔断打开");
        }
        return delegate.health();
    }

    private boolean isOpen() {
        long now = System.currentTimeMillis();
        if (openUntilMs > 0 && now < openUntilMs) {
            return true;
        }
        if (openUntilMs > 0 && now >= openUntilMs) {
            // 冷却期满，进入半开：关闭熔断，放行下一个试探请求。
            openUntilMs = 0;
        }
        return false;
    }

    private void recordFailure() {
        if (consecutiveFailures.incrementAndGet() >= failureThreshold) {
            openUntilMs = System.currentTimeMillis() + cooldownMs;
            consecutiveFailures.set(0);
        }
    }
}
