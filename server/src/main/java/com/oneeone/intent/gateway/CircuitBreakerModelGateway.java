package com.oneeone.intent.gateway;

import com.oneeone.intent.api.ErrorCode;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 熔断装饰器：包装任意 {@link ModelGateway}，在连续失败达到阈值后开启熔断，
 * 冷却期内直接返回 {@link ErrorCode#SERVICE_UNAVAILABLE}，不调用下游，避免形成请求风暴。
 *
 * <p>熔断状态：
 * <ul>
 *   <li>CLOSED：正常透传调用，连续失败计数。</li>
 *   <li>OPEN：连续失败达到阈值，冷却期内拒绝新请求。</li>
 *   <li>HALF_OPEN：冷却期满后只放行一个试探请求（CAS 原子占用），成功则关闭，失败则重新打开。</li>
 * </ul>
 */
public class CircuitBreakerModelGateway implements ModelGateway {
    private enum State { CLOSED, OPEN, HALF_OPEN }

    private enum Access { ALLOW, TRIAL, REJECT }

    private final ModelGateway delegate;
    private final int failureThreshold;
    private final long cooldownMs;

    private final AtomicReference<State> state = new AtomicReference<>(State.CLOSED);
    private final AtomicInteger consecutiveFailures = new AtomicInteger(0);
    private volatile long openUntilMs = 0;

    public CircuitBreakerModelGateway(ModelGateway delegate, int failureThreshold, long cooldownMs) {
        this.delegate = delegate;
        this.failureThreshold = failureThreshold;
        this.cooldownMs = cooldownMs;
    }

    @Override
    public ModelResult complete(ModelTask task) {
        Access access = acquire();
        if (access == Access.REJECT) {
            throw new ModelGatewayException(
                    ErrorCode.SERVICE_UNAVAILABLE,
                    "模型熔断中，冷却期内拒绝请求");
        }
        try {
            ModelResult result = delegate.complete(task);
            onSuccess(access == Access.TRIAL);
            return result;
        } catch (RuntimeException exception) {
            onFailure(access == Access.TRIAL);
            throw exception;
        }
    }

    @Override
    public ModelHealth health() {
        if (state.get() == State.OPEN) {
            ModelHealth delegateHealth = delegate.health();
            return ModelHealth.down(delegateHealth.provider(), delegateHealth.modelId(), "熔断打开");
        }
        return delegate.health();
    }

    /** 申请一次调用许可；同时完成 OPEN → HALF_OPEN 的原子试探权占用。 */
    private Access acquire() {
        while (true) {
            State current = state.get();
            switch (current) {
                case CLOSED:
                    return Access.ALLOW;
                case OPEN:
                    if (System.currentTimeMillis() < openUntilMs) {
                        return Access.REJECT;
                    }
                    // 冷却期满：CAS 原子占用唯一的半开试探权，失败则重试。
                    if (state.compareAndSet(State.OPEN, State.HALF_OPEN)) {
                        return Access.TRIAL;
                    }
                    continue;
                case HALF_OPEN:
                    return Access.REJECT;
                default:
                    return Access.REJECT;
            }
        }
    }

    private void onSuccess(boolean trial) {
        if (trial) {
            state.set(State.CLOSED); // 半开试探成功，关闭熔断
        }
        consecutiveFailures.set(0);
    }

    private void onFailure(boolean trial) {
        if (trial) {
            // 半开试探失败，重新打开熔断。
            state.set(State.OPEN);
            openUntilMs = System.currentTimeMillis() + cooldownMs;
            consecutiveFailures.set(0);
            return;
        }
        if (consecutiveFailures.incrementAndGet() >= failureThreshold
                && state.compareAndSet(State.CLOSED, State.OPEN)) {
            openUntilMs = System.currentTimeMillis() + cooldownMs;
            consecutiveFailures.set(0);
        }
    }
}
