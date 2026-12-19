package com.oneeone.intent.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.oneeone.intent.api.ErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static com.oneeone.intent.gateway.ModelTaskType.NOTIFICATION_CLASSIFICATION;
import static org.junit.jupiter.api.Assertions.*;

class ModelEvaluationTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final ModelOutputValidator validator = new ModelOutputValidator();
    private final MockModelGateway gateway = new MockModelGateway(mapper);

    @Test
    void evaluateFixedCorpus() throws IOException {
        var rows = Files.readAllLines(Path.of("src/test/resources/classification-eval.csv"));
        var seen = new HashSet<String>();
        var times = new ArrayList<Long>();
        var failures = new ArrayList<String>();
        int valid = 0, correct = 0, critical = 0, missed = 0;
        for (String row : rows.subList(1, rows.size())) {
            String[] c = row.split(",", -1);
            assertEquals(8, c.length, row);
            assertTrue(seen.add(c[0]), c[0]);
            boolean sensitive = Set.of("OTP", "FINANCE").contains(c[3]);
            if (sensitive) critical++;
            var input = mapper.createObjectNode().put("title", c[1]).put("content", c[2]);
            var task = new ModelTask(NOTIFICATION_CLASSIFICATION, input, c[0]);
            var expected = mapper.createObjectNode().put("category", c[3]).put("risk", c[4])
                    .put("confidence", c[5]).put("suggestedAction", c[6]).put("reasonCode", c[7]);
            long start = System.nanoTime();
            try {
                var result = gateway.complete(task);
                validator.validate(task.type(), result.output());
                times.add(System.nanoTime() - start);
                valid++;
                if (expected.equals(result.output())) {
                    correct++;
                } else {
                    failures.add(c[0] + " got " + result.output());
                }
                if (sensitive && !"PROTECT".equals(result.output().path("suggestedAction").asText())) {
                    missed++;
                }
            } catch (ModelGatewayException e) {
                times.add(System.nanoTime() - start);
                if (sensitive) missed++;
                failures.add(c[0] + " " + e.getErrorCode());
            }
        }
        assertEquals(24, seen.size());
        assertEquals(12, critical);
        times.sort(Long::compare);
        int n = times.size();
        String summary = String.format(Locale.ROOT,
                "FAKE_ONLY n=%d correct=%d (%.2f%%) valid=%d (%.2f%%) missed=%d/%d p50=%.1fus p95=%.1fus%n",
                n, correct, 100.0 * correct / n, valid, 100.0 * valid / n, missed, critical,
                times.get((n - 1) / 2) / 1000.0, times.get((int) Math.ceil(n * .95) - 1) / 1000.0);
        Files.writeString(Path.of("target/model-evaluation.txt"), summary + String.join(System.lineSeparator(), failures));
        assertEquals(0, missed, failures::toString);
        assertEquals(n, correct, failures::toString);
    }

    @ParameterizedTest
    @ValueSource(strings = {"验证码", "退款", "快递", "促销", "私聊"})
    void generatedDraftRequiresConfirmation(String subject) {
        var task = new ModelTask(ModelTaskType.RULE_COMPILATION,
                mapper.createObjectNode().put("text", subject + "请提醒我"), "draft");
        var draft = gateway.complete(task).output();
        validator.validate(task.type(), draft);
        assertTrue(draft.path("requiresConfirmation").asBoolean());
        assertEquals("ALERT", draft.path("action").asText());
    }

    @ParameterizedTest
    @ValueSource(strings = {"category", "risk", "confidence", "suggestedAction", "reasonCode"})
    void rejectsMissingAndUnknownValues(String field) {
        var output = gateway.complete(new ModelTask(NOTIFICATION_CLASSIFICATION,
                mapper.createObjectNode().put("content", "退款"), "invalid")).output();
        validator.validate(NOTIFICATION_CLASSIFICATION, output);
        ObjectNode missing = output.deepCopy();
        missing.remove(field);
        for (var broken : List.of(missing, missing.deepCopy().put(field, "UNSUPPORTED"))) {
            var error = assertThrows(ModelGatewayException.class,
                    () -> validator.validate(NOTIFICATION_CLASSIFICATION, broken));
            assertEquals(ErrorCode.MODEL_OUTPUT_INVALID, error.getErrorCode());
        }
    }

    @Test
    void slowClassificationReturnsTimeout() {
        var slow = new MockModelGateway(mapper) {
            @Override
            public ModelResult complete(ModelTask task) {
                try {
                    Thread.sleep(2000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return super.complete(task);
            }
        };
        var task = new ModelTask(NOTIFICATION_CLASSIFICATION,
                mapper.createObjectNode().put("content", "[OTP]"), "timeout");
        var timed = new TimeoutModelGateway(slow, 50);
        assertEquals(ErrorCode.MODEL_TIMEOUT,
                assertThrows(ModelGatewayException.class, () -> timed.complete(task)).getErrorCode());
    }
}
