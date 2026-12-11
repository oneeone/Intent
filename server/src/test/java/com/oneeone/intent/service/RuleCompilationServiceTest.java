package com.oneeone.intent.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.oneeone.intent.gateway.MockModelGateway;
import com.oneeone.intent.gateway.ModelOutputValidator;
import org.junit.jupiter.api.Test;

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
}
