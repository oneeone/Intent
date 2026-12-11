package com.oneeone.intent.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.oneeone.intent.api.ErrorCode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 模型输出校验器测试：验证输出先做 JSON 解析，再做必填、类型、长度、范围与
 * 枚举白名单校验，非法结果必须被拒绝，不得进入应用服务。
 */
class ModelOutputValidatorTest {
    private final ModelOutputValidator validator = new ModelOutputValidator();
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void acceptsValidRuleDraft() {
        assertDoesNotThrow(() -> validator.validate(
                ModelTaskType.RULE_COMPILATION, validRuleDraft()));
    }

    @Test
    void acceptsValidClassification() {
        assertDoesNotThrow(() -> validator.validate(
                ModelTaskType.NOTIFICATION_CLASSIFICATION, validClassification()));
    }

    @Test
    void rejectsNonObjectOutput() {
        ModelGatewayException exception = assertThrows(ModelGatewayException.class, () ->
                validator.validate(ModelTaskType.RULE_COMPILATION, objectMapper.readTree("\"not-an-object\"")));
        assertEquals(ErrorCode.MODEL_OUTPUT_INVALID, exception.getErrorCode());
    }

    @Test
    void rejectsRuleDraftWithoutRequiresConfirmation() {
        ObjectNode node = validRuleDraft();
        node.put("requiresConfirmation", false);
        assertInvalid(node);
    }

    @Test
    void rejectsRuleDraftWithUnknownAction() {
        ObjectNode node = validRuleDraft();
        node.put("action", "REBOOT_PHONE");
        assertInvalid(node);
    }

    @Test
    void rejectsRuleDraftWithOutOfRangePriority() {
        ObjectNode node = validRuleDraft();
        node.put("priority", 999);
        assertInvalid(node);
    }

    @Test
    void rejectsClassificationWithUnknownCategory() {
        ObjectNode node = validClassification();
        node.put("category", "SPAM");
        assertInvalid(node);
    }

    @Test
    void rejectsClassificationMissingReasonCode() {
        ObjectNode node = validClassification();
        node.remove("reasonCode");
        assertInvalid(node);
    }

    private void assertInvalid(ObjectNode node) {
        ModelGatewayException exception = assertThrows(ModelGatewayException.class, () ->
                validator.validate(ModelTaskType.RULE_COMPILATION, node));
        assertEquals(ErrorCode.MODEL_OUTPUT_INVALID, exception.getErrorCode());
    }

    private ObjectNode validRuleDraft() {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("name", "待确认规则");
        node.putArray("packageNames");
        ArrayNode keywords = node.putArray("keywords");
        keywords.add("促销");
        ArrayNode categories = node.putArray("categories");
        categories.add("PROMOTION");
        node.put("action", "ARCHIVE");
        node.put("priority", 50);
        node.put("confidence", "MEDIUM");
        node.put("requiresConfirmation", true);
        return node;
    }

    private ObjectNode validClassification() {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("category", "OTP");
        node.put("risk", "HIGH");
        node.put("confidence", "HIGH");
        node.put("suggestedAction", "PROTECT");
        node.put("reasonCode", "OTP_PROTECTED");
        return node;
    }
}
