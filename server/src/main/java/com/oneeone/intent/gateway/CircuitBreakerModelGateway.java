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
 *
 * <p>状态与冷却截止时间被合并成一个不可变快照，通过单个 {@link AtomicReference} 原子发布，
 * 保证并发调用不可能先看到 OPEN、再读到尚未更新的旧截止时间，从而避免“本轮冷却开始前就放行”的竞态。
 */
public class CircuitBreakerModelGateway implements ModelGateway {
    private enum State { CLOSED, OPEN, HALF_OPEN }

    private enum Access { ALLOW, TRIAL, REJECT }

    /** 熔断状态与冷却截止时间的不可变快照，二者一起发布，避免状态与时间不一致。 */
    private static final class Snapshot {
        static final Snapshot CLOSED = new Snapshot(State.CLOSED, 0L);

        final State state;
        final long openUntilMs;

        Snapshot(State state, long openUntilMs) {
            this.state = state;
            this.openUntilMs = openUntilMs;
        }
    }

    private final ModelGateway delegate;
    private final int failureThreshold;
    private final long cooldownMs;

    private final AtomicReference<Snapshot> snapshot = new AtomicReference<>(Snapshot.CLOSED);
    private final AtomicInteger consecutiveFailures = new AtomicInteger(0);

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
        if (snapshot.get().state == State.OPEN) {
            ModelHealth delegateHealth = delegate.health();
            return ModelHealth.down(delegateHealth.provider(), delegateHealth.modelId(), "熔断打开");
        }
        return delegate.health();
    }

    /** 申请一次调用许可；同时完成 OPEN → HALF_OPEN 的原子试探权占用。 */
    private Access acquire() {
        while (true) {
            Snapshot current = snapshot.get();
            switch (current.state) {
                case CLOSED:
                    return Access.ALLOW;
                case OPEN:
                    if (System.currentTimeMillis() < current.openUntilMs) {
                        return Access.REJECT;
                    }
                    // 冷却期满：CAS 原子占用唯一的半开试探权，失败则重试。
                    if (snapshot.compareAndSet(current, new Snapshot(State.HALF_OPEN, 0L))) {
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
            snapshot.set(Snapshot.CLOSED); // 半开试探成功，关闭熔断
        }
        consecutiveFailures.set(0);
    }

    private void onFailure(boolean trial) {
        long openUntilMs = System.currentTimeMillis() + cooldownMs;
        if (trial) {
            // 半开试探失败：状态与新的冷却截止时间一起发布，重新打开熔断。
            snapshot.set(new Snapshot(State.OPEN, openUntilMs));
            consecutiveFailures.set(0);
            return;
        }
        if (consecutiveFailures.incrementAndGet() >= failureThreshold) {
            openClosed();
            consecutiveFailures.set(0);
        }
    }

    /** 从 CLOSED 原子地切换到 OPEN，并把新的冷却截止时间一并写入，避免并发竞态。 */
    private void openClosed() {
        long openUntilMs = System.currentTimeMillis() + cooldownMs;
        while (true) {
            Snapshot current = snapshot.get();
            if (current.state != State.CLOSED) {
                // 已被其他线程打开或进入半开，无需重复打开。
                return;
            }
            if (snapshot.compareAndSet(current, new Snapshot(State.OPEN, openUntilMs))) {
                return;
            }
        }
    }
}
