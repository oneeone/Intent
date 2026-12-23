package com.oneeone.intent.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 首个模型（MockModelGateway）的固定评测样例。
 *
 * <p>样例覆盖验证码、金融、物流、促销和模糊五类输入，断言模型输出的枚举字段与
 * 保护策略稳定一致，作为后续接入真实模型时对拍同一批样例的基线。
 */
class MockModelGatewayTest {
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final MockModelGateway gateway = new MockModelGateway(objectMapper);

    @Test
    void ruleCompilationParsesPromotionRule() {
        ModelResult result = gateway.complete(compileTask("促销广告"));
        JsonNode draft = result.output();

        assertEquals("ARCHIVE", draft.path("action").asText());
        assertEquals("PROMOTION", draft.path("categories").get(0).asText());
        assertEquals("促销", draft.path("keywords").get(0).asText());
        assertEquals(50, draft.path("priority").asInt());
        assertTrue(draft.path("requiresConfirmation").asBoolean());
        assertEquals("mock", result.profile().provider());
    }

    @Test
    void ruleCompilationParsesOtpRuleAsAlert() {
        ModelResult result = gateway.complete(compileTask("验证码很重要，必须提醒我"));
        JsonNode draft = result.output();

        assertEquals("ALERT", draft.path("action").asText());
        assertEquals("OTP", draft.path("categories").get(0).asText());
        assertEquals(80, draft.path("priority").asInt());
    }

    @Test
    void classificationProtectsOtp() {
        JsonNode out = gateway.complete(classifyTask("安全验证", "您的验证码为 [OTP]")).output();
        assertEquals("OTP", out.path("category").asText());
        assertEquals("HIGH", out.path("risk").asText());
        assertEquals("PROTECT", out.path("suggestedAction").asText());
        assertEquals("OTP_PROTECTED", out.path("reasonCode").asText());
    }

    @Test
    void classificationProtectsFinance() {
        JsonNode out = gateway.complete(classifyTask("交易提醒", "您有一笔扣款 [AMOUNT]")).output();
        assertEquals("FINANCE", out.path("category").asText());
        assertEquals("CRITICAL", out.path("risk").asText());
        assertEquals("PROTECT", out.path("suggestedAction").asText());
    }

    @Test
    void classificationArchivesLogistics() {
        JsonNode out = gateway.complete(classifyTask("物流通知", "您的包裹正在配送中")).output();
        assertEquals("LOGISTICS", out.path("category").asText());
        assertEquals("ARCHIVE", out.path("suggestedAction").asText());
    }

    @Test
    void classificationProtectsUnknownOnLowConfidence() {
        JsonNode out = gateway.complete(classifyTask("应用消息", "点击查看最新动态")).output();
        assertEquals("UNKNOWN", out.path("category").asText());
        assertEquals("LOW", out.path("confidence").asText());
        assertEquals("PROTECT", out.path("suggestedAction").asText());
    }

    @Test
    void classificationAlertsHumanPrivateMessage() {
        JsonNode out = gateway.complete(classifyTask("新消息", "对方发来一条私聊")).output();
        assertEquals("HUMAN_MESSAGE", out.path("category").asText());
        assertEquals("ALERT", out.path("suggestedAction").asText());
        assertEquals("HUMAN_MESSAGE", out.path("reasonCode").asText());
    }

    @Test
    void classificationKeepsLogisticsMessageAsLogistics() {
        JsonNode out = gateway.complete(
                classifyTask("包裹状态更新", "您的包裹已到达配送站，点击查看物流消息")).output();
        assertEquals("LOGISTICS", out.path("category").asText());
        assertEquals("ARCHIVE", out.path("suggestedAction").asText());
    }

    @Test
    void classificationKeepsPromotionMessageAsPromotion() {
        JsonNode out = gateway.complete(
                classifyTask("限时优惠", "您有一张满减券，查看优惠消息")).output();
        assertEquals("PROMOTION", out.path("category").asText());
        assertEquals("ARCHIVE", out.path("suggestedAction").asText());
    }

    @Test
    void classificationProtectsRefundFinance() {
        JsonNode out = gateway.complete(
                classifyTask("退款到账", "您的退款 [amount] 已原路退回")).output();
        assertEquals("FINANCE", out.path("category").asText());
        assertEquals("CRITICAL", out.path("risk").asText());
        assertEquals("PROTECT", out.path("suggestedAction").asText());
    }

    @Test
    void redactedCardTakesPrecedenceOverPromotionAndLogistics() {
        for (String title : List.of("限时优惠", "物流消息")) {
            var out = gateway.complete(classifyTask(title, "尾号 [BANK_CARD] 请核对")).output();
            assertEquals("FINANCE", out.path("category").asText());
            assertEquals("CRITICAL", out.path("risk").asText());
            assertEquals("FINANCE_PROTECTED", out.path("reasonCode").asText());
            assertEquals("PROTECT", out.path("suggestedAction").asText());
        }
    }

    @Test
    void evaluationSamplesAreDeterministic() {
        List<String> otpSamples = List.of("您的验证码为 [OTP]", "验证码：123456", "动态码已发送");
        for (String text : otpSamples) {
            JsonNode out = gateway.complete(classifyTask("验证", text)).output();
            assertEquals("OTP", out.path("category").asText(), "输入应稳定识别为验证码: " + text);
            assertEquals("PROTECT", out.path("suggestedAction").asText());
        }

        Stream.of("促销", "广告", "优惠券", "折扣").forEach(keyword -> {
            JsonNode out = gateway.complete(classifyTask("推广", keyword)).output();
            assertEquals("PROMOTION", out.path("category").asText(), "促销类应稳定识别: " + keyword);
            assertEquals("ARCHIVE", out.path("suggestedAction").asText());
        });
    }

    @Test
    void healthReportsMockAvailable() {
        ModelHealth health = gateway.health();
        assertTrue(health.available());
        assertEquals("mock", health.provider());
    }

    private ModelTask compileTask(String text) {
        ObjectNode input = objectMapper.createObjectNode();
        input.put("text", text);
        input.put("locale", "zh-CN");
        return new ModelTask(ModelTaskType.RULE_COMPILATION, input, "req-compile");
    }

    private ModelTask classifyTask(String title, String content) {
        ObjectNode input = objectMapper.createObjectNode();
        input.put("eventId", "evt-1");
        input.put("packageName", "com.example.app");
        input.put("title", title);
        input.put("content", content);
        return new ModelTask(ModelTaskType.NOTIFICATION_CLASSIFICATION, input, "req-classify");
    }
}
