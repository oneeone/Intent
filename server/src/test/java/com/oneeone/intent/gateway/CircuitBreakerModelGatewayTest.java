package com.oneeone.intent.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.oneeone.intent.api.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 熔断装饰器测试：连续失败达到阈值后打开熔断，冷却期内拒绝请求；冷却期满后半开放行
 * 唯一一个试探请求，成功即关闭，失败则重新打开。
 */
class CircuitBreakerModelGatewayTest {
    private static final int THRESHOLD = 3;
    private static final long COOLDOWN_MS = 60;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private FailingGateway delegate;
    private CircuitBreakerModelGateway breaker;

    @BeforeEach
    void setUp() {
        delegate = new FailingGateway(objectMapper);
        breaker = new CircuitBreakerModelGateway(delegate, THRESHOLD, COOLDOWN_MS);
    }

    @Test
    void opensCircuitAfterConsecutiveFailures() {
        failTimes(THRESHOLD);

        delegate.fail = false;
        ModelGatewayException exception = assertThrows(ModelGatewayException.class,
                () -> breaker.complete(task()));
        assertEquals(ErrorCode.SERVICE_UNAVAILABLE, exception.getErrorCode());
        assertFalse(breaker.health().available());
    }

    @Test
    void recoversAfterCooldown() throws InterruptedException {
        failTimes(THRESHOLD);
        Thread.sleep(COOLDOWN_MS + 30);

        delegate.fail = false;
        assertDoesNotThrow(() -> breaker.complete(task()));
        assertTrue(breaker.health().available());
    }

    @Test
    void successResetsConsecutiveFailureCount() {
        delegate.fail = true;
        assertThrows(ModelGatewayException.class, () -> breaker.complete(task()));
        assertThrows(ModelGatewayException.class, () -> breaker.complete(task()));

        delegate.fail = false;
        breaker.complete(task());

        // 成功后计数归零：再失败一次不应触发熔断，异常应来自下游而不是熔断器。
        delegate.fail = true;
        ModelGatewayException exception = assertThrows(ModelGatewayException.class,
                () -> breaker.complete(task()));
        assertEquals(ErrorCode.MODEL_TIMEOUT, exception.getErrorCode());
        assertTrue(breaker.health().available());
    }

    @Test
    void halfOpenAllowsOnlyOneTrialRequest() throws Exception {
        failTimes(THRESHOLD);
        Thread.sleep(COOLDOWN_MS + 30);

        // 让唯一试探请求在 delegate 内阻塞，保持半开状态，观察并发请求是否被快速拒绝。
        CountDownLatch trialEntered = new CountDownLatch(1);
        CountDownLatch releaseTrial = new CountDownLatch(1);
        delegate.fail = false;
        delegate.entered = trialEntered;
        delegate.release = releaseTrial;
        delegate.calls.set(0);

        int n = 20;
        ExecutorService pool = Executors.newFixedThreadPool(n + 1);
        try {
            Future<?> trialFuture = pool.submit(() -> breaker.complete(task()));
            assertTrue(trialEntered.await(5, TimeUnit.SECONDS), "试探请求应进入下游");

            CountDownLatch start = new CountDownLatch(1);
            List<Future<Integer>> futures = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    try {
                        breaker.complete(task());
                        return 0;
                    } catch (ModelGatewayException exception) {
                        return exception.getErrorCode() == ErrorCode.SERVICE_UNAVAILABLE ? 1 : 0;
                    }
                }));
            }
            start.countDown();

            int rejected = 0;
            for (Future<Integer> future : futures) {
                rejected += future.get(5, TimeUnit.SECONDS);
            }

            assertEquals(n, rejected, "半开期间并发请求应全部被快速拒绝");
            assertEquals(1, delegate.calls.get(), "半开期间应只有一个试探请求到达下游");

            releaseTrial.countDown();
            trialFuture.get(5, TimeUnit.SECONDS);
            assertTrue(breaker.health().available(), "试探成功后熔断应关闭");
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void trialFailureReopensCircuit() throws InterruptedException {
        failTimes(THRESHOLD);
        Thread.sleep(COOLDOWN_MS + 30);

        // 试探请求失败：应重新打开熔断并重新进入冷却。
        delegate.fail = true;
        assertThrows(ModelGatewayException.class, () -> breaker.complete(task()));
        assertFalse(breaker.health().available());

        // 重新冷却期内即使下游恢复也不放行。
        delegate.fail = false;
        ModelGatewayException exception = assertThrows(ModelGatewayException.class,
                () -> breaker.complete(task()));
        assertEquals(ErrorCode.SERVICE_UNAVAILABLE, exception.getErrorCode());
    }

    @Test
    void rejectsAllRequestsWhileOpenUnderConcurrency() throws Exception {
        failTimes(THRESHOLD);
        delegate.fail = false;
        delegate.calls.set(0);

        int n = 100;
        ExecutorService pool = Executors.newFixedThreadPool(n);
        try {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<Integer>> futures = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    try {
                        breaker.complete(task());
                        return 0;
                    } catch (ModelGatewayException exception) {
                        return exception.getErrorCode() == ErrorCode.SERVICE_UNAVAILABLE ? 1 : 0;
                    }
                }));
            }
            start.countDown();

            int rejected = 0;
            for (Future<Integer> future : futures) {
                rejected += future.get(5, TimeUnit.SECONDS);
            }

            assertEquals(n, rejected, "冷却期内并发请求应全部被快速拒绝");
            assertEquals(0, delegate.calls.get(), "冷却期内不应再调用下游");
        } finally {
            pool.shutdownNow();
        }
    }

    private void failTimes(int times) {
        delegate.fail = true;
        for (int i = 0; i < times; i++) {
            assertThrows(ModelGatewayException.class, () -> breaker.complete(task()));
        }
    }

    private ModelTask task() {
        ObjectNode input = objectMapper.createObjectNode();
        input.put("text", "促销别提醒");
        input.put("locale", "zh-CN");
        return new ModelTask(ModelTaskType.RULE_COMPILATION, input, "req-1");
    }

    private static class FailingGateway implements ModelGateway {
        private final ObjectMapper objectMapper;
        volatile boolean fail = false;
        volatile CountDownLatch entered = null;
        volatile CountDownLatch release = null;
        final AtomicInteger calls = new AtomicInteger(0);

        FailingGateway(ObjectMapper objectMapper) {
            this.objectMapper = objectMapper;
        }

        @Override
        public ModelResult complete(ModelTask task) {
            calls.incrementAndGet();
            if (fail) {
                throw new ModelGatewayException(ErrorCode.MODEL_TIMEOUT, "模拟模型超时");
            }
            if (entered != null) {
                entered.countDown();
            }
            if (release != null) {
                try {
                    release.await();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("被中断", exception);
                }
            }
            ObjectNode output = objectMapper.createObjectNode();
            output.put("name", "待确认规则");
            output.put("action", "ARCHIVE");
            output.put("priority", 50);
            output.put("confidence", "MEDIUM");
            output.put("requiresConfirmation", true);
            return new ModelResult(output, new ModelProfile("fake", "fake-1", "p1", "1.0"), 0);
        }

        @Override
        public ModelHealth health() {
            return ModelHealth.up("fake", "fake-1");
        }
    }
}
