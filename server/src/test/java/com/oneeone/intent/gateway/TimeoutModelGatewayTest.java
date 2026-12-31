package com.oneeone.intent.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.oneeone.intent.api.ErrorCode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 超时装饰器测试：超过时间预算抛出 MODEL_TIMEOUT，正常结果与下游异常原样透传。
 */
class TimeoutModelGatewayTest {
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void returnsResultWithinBudget() {
        ModelGateway delegate = new StubGateway(0, null);
        TimeoutModelGateway gateway = new TimeoutModelGateway(delegate, 200);

        ModelResult result = gateway.complete(task());

        assertEquals("mock", result.profile().provider());
    }

    @Test
    void timesOutSlowDelegate() {
        ModelGateway delegate = new StubGateway(500, null);
        TimeoutModelGateway gateway = new TimeoutModelGateway(delegate, 50);

        ModelGatewayException exception = assertThrows(ModelGatewayException.class,
                () -> gateway.complete(task()));
        assertEquals(ErrorCode.MODEL_TIMEOUT, exception.getErrorCode());
    }

    @Test
    void propagatesDelegateException() {
        ModelGatewayException expected = new ModelGatewayException(ErrorCode.SERVICE_UNAVAILABLE, "下游不可用");
        ModelGateway delegate = new StubGateway(0, expected);
        TimeoutModelGateway gateway = new TimeoutModelGateway(delegate, 200);

        ModelGatewayException exception = assertThrows(ModelGatewayException.class,
                () -> gateway.complete(task()));
        assertEquals(ErrorCode.SERVICE_UNAVAILABLE, exception.getErrorCode());
    }

    @Test
    void reportsHealthFromDelegate() {
        ModelGateway delegate = new StubGateway(0, null);
        TimeoutModelGateway gateway = new TimeoutModelGateway(delegate, 200);

        assertTrue(gateway.health().available());
    }

    private ModelTask task() {
        ObjectNode input = objectMapper.createObjectNode();
        input.put("text", "促销广告");
        input.put("locale", "zh-CN");
        return new ModelTask(ModelTaskType.RULE_COMPILATION, input, "req-1");
    }

    private static class StubGateway implements ModelGateway {
        private final long delayMs;
        private final RuntimeException failure;

        StubGateway(long delayMs, RuntimeException failure) {
            this.delayMs = delayMs;
            this.failure = failure;
        }

        @Override
        public ModelResult complete(ModelTask task) {
            if (failure != null) {
                throw failure;
            }
            if (delayMs > 0) {
                try {
                    Thread.sleep(delayMs);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("被中断", exception);
                }
            }
            return new ModelResult(
                    new ObjectMapper().createObjectNode(),
                    new ModelProfile("mock", "intent-mock-1", "prompt-v1", "1.0"),
                    0);
        }

        @Override
        public ModelHealth health() {
            return ModelHealth.up("mock", "intent-mock-1");
        }
    }
}
