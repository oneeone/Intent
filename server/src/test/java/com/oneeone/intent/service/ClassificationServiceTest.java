package com.oneeone.intent.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.oneeone.intent.gateway.MockModelGateway;
import com.oneeone.intent.gateway.ModelOutputValidator;
import org.junit.jupiter.api.Test;

import static com.oneeone.intent.api.ApiModels.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 通知分类应用服务的端到端测试：脱敏通知 → 模型网关 → Schema 校验 → 受约束分类候选。
 * 高风险与低置信度结果都必须明确标记，云端只返回建议而非最终动作。
 */
class ClassificationServiceTest {
    private final ClassificationService service = new ClassificationService(
            new MockModelGateway(new ObjectMapper()),
            new ModelOutputValidator(),
            new ObjectMapper()
    );

    @Test
    void classifiesOtpAsProtected() {
        ClassificationResponse response = service.classify(new ClassifyNotificationRequest(
                "evt-1", "com.example.bank", "安全验证", "您的验证码为 [OTP]", null));

        assertEquals(NotificationCategory.OTP, response.category());
        assertEquals(RiskLevel.HIGH, response.risk());
        assertEquals(DecisionAction.PROTECT, response.suggestedAction());
        assertEquals("OTP_PROTECTED", response.reasonCode());
        assertEquals("mock", response.modelProfile().provider());
    }

    @Test
    void classifiesUnknownWithLowConfidenceAsProtect() {
        ClassificationResponse response = service.classify(new ClassifyNotificationRequest(
                "evt-2", "com.example.app", "应用消息", "点击查看最新动态", null));

        assertEquals(NotificationCategory.UNKNOWN, response.category());
        assertEquals(ConfidenceLevel.LOW, response.confidence());
        assertEquals(DecisionAction.PROTECT, response.suggestedAction());
    }
}
