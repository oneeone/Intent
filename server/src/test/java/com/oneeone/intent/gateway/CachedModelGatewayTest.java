package com.oneeone.intent.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 缓存装饰器测试：相同输入命中缓存不重复调用下游，不同输入或过期后重新调用。
 */
class CachedModelGatewayTest {
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void cachesIdenticalInput() {
        AtomicInteger calls = new AtomicInteger(0);
        ModelGateway delegate = new CountingGateway(calls);
        CachedModelGateway gateway = new CachedModelGateway(delegate, 60_000, 16);

        ModelResult first = gateway.complete(task("促销广告"));
        ModelResult second = gateway.complete(task("促销广告"));

        assertEquals(1, calls.get(), "相同输入应只调用下游一次");
        assertEquals(first.output(), second.output());
    }

    @Test
    void missesForDifferentInput() {
        AtomicInteger calls = new AtomicInteger(0);
        ModelGateway delegate = new CountingGateway(calls);
        CachedModelGateway gateway = new CachedModelGateway(delegate, 60_000, 16);

        gateway.complete(task("促销广告"));
        gateway.complete(task("验证码提醒"));

        assertEquals(2, calls.get(), "不同输入应各自调用下游");
    }

    @Test
    void expiresAfterTtl() throws InterruptedException {
        AtomicInteger calls = new AtomicInteger(0);
        ModelGateway delegate = new CountingGateway(calls);
        CachedModelGateway gateway = new CachedModelGateway(delegate, 40, 16);

        gateway.complete(task("促销广告"));
        Thread.sleep(80);
        gateway.complete(task("促销广告"));

        assertEquals(2, calls.get(), "缓存过期后应重新调用下游");
    }

    @Test
    void fullCacheEvictsLeastRecentlyUsedEntry() {
        AtomicInteger calls = new AtomicInteger();
        var gateway = new CachedModelGateway(new CountingGateway(calls), 60_000, 2);
        for (String key : new String[]{"A", "B", "A", "C", "C", "A"}) {
            gateway.complete(task(key));
        }
        assertEquals(3, calls.get());
        gateway.complete(task("B"));
        assertEquals(4, calls.get());
    }

    @Test
    void rejectsInvalidResultsAndIsolatesMutableResponses() {
        AtomicInteger calls = new AtomicInteger();
        var downstream = new CountingGateway(calls) {
            @Override
            public ModelResult complete(ModelTask task) {
                var result = super.complete(task);
                if (calls.get() == 1) {
                    ((ObjectNode) result.output()).put("requiresConfirmation", false);
                }
                return result;
            }
        };
        var gateway = new CachedModelGateway(downstream, 60_000, 2);
        var request = task("促销");
        var failure = org.junit.jupiter.api.Assertions.assertThrows(
                ModelGatewayException.class, () -> gateway.complete(request));
        assertEquals("MODEL_OUTPUT_INVALID", failure.getErrorCode().name());
        for (int i = 0; i < 3; i++) {
            ObjectNode draft = (ObjectNode) gateway.complete(request).output();
            assertEquals("ARCHIVE", draft.path("action").asText());
            draft.removeAll();
        }
        assertEquals(2, calls.get());
    }

    private ModelTask task(String text) {
        ObjectNode input = objectMapper.createObjectNode();
        input.put("text", text);
        input.put("locale", "zh-CN");
        return new ModelTask(ModelTaskType.RULE_COMPILATION, input, "req-1");
    }

    private static class CountingGateway implements ModelGateway {
        private final AtomicInteger calls;

        CountingGateway(AtomicInteger calls) {
            this.calls = calls;
        }

        @Override
        public ModelResult complete(ModelTask task) {
            calls.incrementAndGet();
            ObjectNode output = new ObjectMapper().createObjectNode();
            output.put("name", "待确认规则");
            output.put("action", "ARCHIVE");
            output.put("priority", 50);
            output.put("confidence", "MEDIUM");
            output.put("requiresConfirmation", true);
            return new ModelResult(output, new ModelProfile("mock", "intent-mock-1", "prompt-v1", "1.0"), 0);
        }

        @Override
        public ModelHealth health() {
            return ModelHealth.up("mock", "intent-mock-1");
        }
    }
}
