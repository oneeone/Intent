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
 * 模型输出校验器测试：验证输出先做 JSON 解析，再做必填、类型、长度、范围、
 * 枚举白名单、additionalProperties 与 uniqueItems 校验，非法结果必须被拒绝。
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
    void acceptsValidRuleDraftWithTimeWindowAndExceptions() {
        ObjectNode node = validRuleDraft();
        ObjectNode timeWindow = objectMapper.createObjectNode();
        timeWindow.put("startMinute", 0);
        timeWindow.put("endMinute", 60);
        ArrayNode days = timeWindow.putArray("days");
        days.add("MONDAY");
        days.add("TUESDAY");
        node.set("timeWindow", timeWindow);

        ObjectNode exceptions = objectMapper.createObjectNode();
        ArrayNode exKeywords = exceptions.putArray("keywords");
        exKeywords.add("家人");
        ArrayNode exCategories = exceptions.putArray("categories");
        exCategories.add("HUMAN_MESSAGE");
        node.set("exceptions", exceptions);

        assertDoesNotThrow(() -> validator.validate(ModelTaskType.RULE_COMPILATION, node));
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
        assertInvalid(ModelTaskType.RULE_COMPILATION, node);
    }

    @Test
    void rejectsRuleDraftWithUnknownAction() {
        ObjectNode node = validRuleDraft();
        node.put("action", "REBOOT_PHONE");
        assertInvalid(ModelTaskType.RULE_COMPILATION, node);
    }

    @Test
    void rejectsRuleDraftWithOutOfRangePriority() {
        ObjectNode node = validRuleDraft();
        node.put("priority", 999);
        assertInvalid(ModelTaskType.RULE_COMPILATION, node);
    }

    @Test
    void rejectsRuleDraftWithPriorityBeyondIntRange() {
        ObjectNode node = validRuleDraft();
        node.put("priority", 4294967296L);
        assertInvalid(ModelTaskType.RULE_COMPILATION, node);
    }

    @Test
    void rejectsRuleDraftWithExplicitNullKeywords() {
        ObjectNode node = validRuleDraft();
        node.set("keywords", objectMapper.nullNode());
        assertInvalid(ModelTaskType.RULE_COMPILATION, node);
    }

    @Test
    void rejectsRuleDraftWithExplicitNullCategories() {
        ObjectNode node = validRuleDraft();
        node.set("categories", objectMapper.nullNode());
        assertInvalid(ModelTaskType.RULE_COMPILATION, node);
    }

    @Test
    void rejectsRuleDraftWithEqualTimeWindowMinutes() {
        ObjectNode node = validRuleDraft();
        ObjectNode timeWindow = objectMapper.createObjectNode();
        timeWindow.put("startMinute", 60);
        timeWindow.put("endMinute", 60);
        node.set("timeWindow", timeWindow);
        assertInvalid(ModelTaskType.RULE_COMPILATION, node);
    }

    @Test
    void rejectsRuleDraftWithExplicitNullDays() {
        ObjectNode node = validRuleDraft();
        ObjectNode timeWindow = objectMapper.createObjectNode();
        timeWindow.put("startMinute", 0);
        timeWindow.put("endMinute", 60);
        timeWindow.set("days", objectMapper.nullNode());
        node.set("timeWindow", timeWindow);
        assertInvalid(ModelTaskType.RULE_COMPILATION, node);
    }

    @Test
    void rejectsRuleDraftWithUnknownField() {
        ObjectNode node = validRuleDraft();
        node.put("extraField", "should-be-rejected");
        assertInvalid(ModelTaskType.RULE_COMPILATION, node);
    }

    @Test
    void rejectsRuleDraftWithDuplicateKeyword() {
        ObjectNode node = validRuleDraft();
        ArrayNode keywords = (ArrayNode) node.get("keywords");
        keywords.add("促销");
        assertInvalid(ModelTaskType.RULE_COMPILATION, node);
    }

    @Test
    void rejectsRuleDraftWithStringTimeWindow() {
        ObjectNode node = validRuleDraft();
        node.put("timeWindow", "not-an-object");
        assertInvalid(ModelTaskType.RULE_COMPILATION, node);
    }

    @Test
    void rejectsRuleDraftWithOutOfRangeStartMinute() {
        ObjectNode node = validRuleDraft();
        ObjectNode timeWindow = objectMapper.createObjectNode();
        timeWindow.put("startMinute", 1440);
        timeWindow.put("endMinute", 60);
        node.set("timeWindow", timeWindow);
        assertInvalid(ModelTaskType.RULE_COMPILATION, node);
    }

    @Test
    void rejectsRuleDraftWithUnknownTimeWindowField() {
        ObjectNode node = validRuleDraft();
        ObjectNode timeWindow = objectMapper.createObjectNode();
        timeWindow.put("startMinute", 0);
        timeWindow.put("endMinute", 60);
        timeWindow.put("timezone", "Asia/Shanghai");
        node.set("timeWindow", timeWindow);
        assertInvalid(ModelTaskType.RULE_COMPILATION, node);
    }

    @Test
    void rejectsRuleDraftWithDuplicateDay() {
        ObjectNode node = validRuleDraft();
        ObjectNode timeWindow = objectMapper.createObjectNode();
        timeWindow.put("startMinute", 0);
        timeWindow.put("endMinute", 60);
        ArrayNode days = timeWindow.putArray("days");
        days.add("MONDAY");
        days.add("MONDAY");
        node.set("timeWindow", timeWindow);
        assertInvalid(ModelTaskType.RULE_COMPILATION, node);
    }

    @Test
    void rejectsRuleDraftWithStringExceptions() {
        ObjectNode node = validRuleDraft();
        node.put("exceptions", "not-an-object");
        assertInvalid(ModelTaskType.RULE_COMPILATION, node);
    }

    @Test
    void rejectsRuleDraftWithUnknownExceptionsField() {
        ObjectNode node = validRuleDraft();
        ObjectNode exceptions = objectMapper.createObjectNode();
        exceptions.put("contacts", "妈妈");
        node.set("exceptions", exceptions);
        assertInvalid(ModelTaskType.RULE_COMPILATION, node);
    }

    @Test
    void rejectsRuleDraftWithDuplicateExceptionsKeyword() {
        ObjectNode node = validRuleDraft();
        ObjectNode exceptions = objectMapper.createObjectNode();
        ArrayNode keywords = exceptions.putArray("keywords");
        keywords.add("家人");
        keywords.add("家人");
        node.set("exceptions", exceptions);
        assertInvalid(ModelTaskType.RULE_COMPILATION, node);
    }

    @Test
    void rejectsClassificationWithUnknownCategory() {
        ObjectNode node = validClassification();
        node.put("category", "SPAM");
        assertInvalid(ModelTaskType.NOTIFICATION_CLASSIFICATION, node);
    }

    @Test
    void rejectsClassificationMissingReasonCode() {
        ObjectNode node = validClassification();
        node.remove("reasonCode");
        assertInvalid(ModelTaskType.NOTIFICATION_CLASSIFICATION, node);
    }

    @Test
    void rejectsClassificationWithUnknownField() {
        ObjectNode node = validClassification();
        node.put("extra", "should-be-rejected");
        assertInvalid(ModelTaskType.NOTIFICATION_CLASSIFICATION, node);
    }

    @Test
    void rejectsUnsafeCloudActionsAndLegacyFinanceReason() {
        for (String category : new String[]{"OTP", "FINANCE"}) {
            ObjectNode node = validClassification().put("category", category)
                    .put("risk", "LOW").put("suggestedAction", "ARCHIVE").put("reasonCode", "PROMOTION");
            assertInvalid(ModelTaskType.NOTIFICATION_CLASSIFICATION, node);
        }
        assertInvalid(ModelTaskType.NOTIFICATION_CLASSIFICATION,
                validClassification().put("category", "FINANCE").put("reasonCode", "FINANCE"));
        assertInvalid(ModelTaskType.NOTIFICATION_CLASSIFICATION,
                validClassification().put("category", "PROMOTION").put("suggestedAction", "ARCHIVE"));
    }

    @Test
    void rejectsUnprotectedHighRiskOrLowConfidenceEvenForOrdinaryCategories() {
        var candidate = validClassification().put("category", "PROMOTION")
                .put("reasonCode", "PROMOTION").put("suggestedAction", "ARCHIVE");
        for (String risk : new String[]{"HIGH", "CRITICAL"}) {
            assertInvalid(ModelTaskType.NOTIFICATION_CLASSIFICATION, candidate.put("risk", risk));
        }
        assertInvalid(ModelTaskType.NOTIFICATION_CLASSIFICATION,
                candidate.put("risk", "LOW").put("confidence", "LOW"));
        validator.validate(ModelTaskType.NOTIFICATION_CLASSIFICATION, candidate.put("suggestedAction", "PROTECT"));
    }

    private void assertInvalid(ModelTaskType type, ObjectNode node) {
        ModelGatewayException exception = assertThrows(ModelGatewayException.class, () ->
                validator.validate(type, node));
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
