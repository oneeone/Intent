package com.oneeone.intent.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.oneeone.intent.gateway.MockModelGateway;
import com.oneeone.intent.gateway.ModelGateway;
import com.oneeone.intent.gateway.ModelHealth;
import com.oneeone.intent.gateway.ModelOutputValidator;
import com.oneeone.intent.gateway.ModelProfile;
import com.oneeone.intent.gateway.ModelResult;
import com.oneeone.intent.gateway.ModelTask;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.oneeone.intent.api.ApiModels.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 规则编译应用服务的端到端测试：自然语言输入 → 模型网关 → Schema 校验 → 受约束 RuleDraft。
 * 验证“至少一类自然语言规则可解析”的验收口径。
 */
class RuleCompilationServiceTest {
    private final RuleCompilationService service = new RuleCompilationService(
            new MockModelGateway(new ObjectMapper()),
            new ModelOutputValidator(),
            new ObjectMapper()
    );

    @Test
    void compilesNaturalLanguageToConfirmedDraft() {
        RuleDraftResponse response = service.compile(new CompileRuleRequest("促销广告", "zh-CN"));

        RuleDraft draft = response.draft();
        assertEquals(DecisionAction.ARCHIVE, draft.action());
        assertTrue(draft.requiresConfirmation(), "云端草案必须由用户确认后才能落库");
        assertEquals(ConfidenceLevel.MEDIUM, draft.confidence());
        assertTrue(draft.keywords().contains("促销"));
        assertTrue(draft.categories().contains(NotificationCategory.PROMOTION));
        assertEquals("mock", response.modelProfile().provider());
        assertTrue(!response.warnings().isEmpty());
    }

    @Test
    void compilesOtpExpressionAsAlert() {
        RuleDraftResponse response = service.compile(new CompileRuleRequest("验证码很重要必须提醒", "zh-CN"));

        assertEquals(DecisionAction.ALERT, response.draft().action());
        assertTrue(response.draft().categories().contains(NotificationCategory.OTP));
    }

    @Test
    void mapsTimeWindowAndExceptionsToDraft() {
        ObjectMapper mapper = new ObjectMapper();
        ModelGateway gateway = new ModelGateway() {
            @Override
            public ModelResult complete(ModelTask task) {
                ObjectNode output = mapper.createObjectNode();
                output.put("name", "夜间促销静默");
                output.putArray("packageNames");
                ArrayNode keywords = output.putArray("keywords");
                keywords.add("促销");
                ArrayNode categories = output.putArray("categories");
                categories.add("PROMOTION");
                output.put("action", "SILENCE");
                output.put("priority", 60);
                output.put("confidence", "MEDIUM");
                output.put("requiresConfirmation", true);

                ObjectNode timeWindow = output.putObject("timeWindow");
                timeWindow.put("startMinute", 1320);
                timeWindow.put("endMinute", 420);
                ArrayNode days = timeWindow.putArray("days");
                days.add("MONDAY");
                days.add("TUESDAY");

                ObjectNode exceptions = output.putObject("exceptions");
                ArrayNode exCategories = exceptions.putArray("categories");
                exCategories.add("HUMAN_MESSAGE");
                ArrayNode exTitleKeywords = exceptions.putArray("titleKeywords");
                exTitleKeywords.add("妈妈");

                return new ModelResult(output, new ModelProfile("mock", "intent-mock-1", "prompt-v1", "1.0"), 0);
            }

            @Override
            public ModelHealth health() {
                return ModelHealth.up("mock", "intent-mock-1");
            }
        };
        RuleCompilationService custom = new RuleCompilationService(gateway, new ModelOutputValidator(), mapper);

        RuleDraftResponse response = custom.compile(new CompileRuleRequest("夜间促销静默", "zh-CN"));

        assertEquals(1320, response.draft().timeWindow().startMinute());
        assertEquals(420, response.draft().timeWindow().endMinute());
        assertEquals(List.of("MONDAY", "TUESDAY"), response.draft().timeWindow().days());
        assertTrue(response.draft().exceptions().categories().contains(NotificationCategory.HUMAN_MESSAGE));
        assertTrue(response.draft().exceptions().titleKeywords().contains("妈妈"));
    }
}
