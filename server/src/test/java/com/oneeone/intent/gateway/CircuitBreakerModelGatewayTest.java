package com.oneeone.intent.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.oneeone.intent.api.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 熔断装饰器测试：连续失败达到阈值后打开熔断，冷却期内拒绝请求；冷却期满后半开放行，
 * 成功即关闭，失败则重新打开。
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
        boolean fail = false;

        FailingGateway(ObjectMapper objectMapper) {
            this.objectMapper = objectMapper;
        }

        @Override
        public ModelResult complete(ModelTask task) {
            if (fail) {
                throw new ModelGatewayException(ErrorCode.MODEL_TIMEOUT, "模拟模型超时");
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
