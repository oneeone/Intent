package com.oneeone.intent.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.oneeone.intent.api.ApiModels.ConfidenceLevel;
import com.oneeone.intent.api.ApiModels.DecisionAction;
import com.oneeone.intent.api.ApiModels.NotificationCategory;
import com.oneeone.intent.api.ApiModels.RiskLevel;
import com.oneeone.intent.api.ErrorCode;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 模型输出校验器。模型输出先做 JSON 解析，再按任务类型做与 {@code contracts/schemas/rule-draft.schema.json}
 * 及 OpenAPI 分类响应等价的 Schema 校验：必填字段、类型、长度、范围、枚举白名单、{@code additionalProperties: false}
 * 与数组 {@code uniqueItems}，以及 {@code timeWindow} / {@code exceptions} 的嵌套约束。
 *
 * <p>首版只接入 Mock 模型，这里使用显式校验实现等价约束；接入真实模型后可替换为
 * 通用 JSON Schema 校验器，但枚举白名单与 {@code requiresConfirmation=true} 等安全不变量不得放松。
 */
@Component
public class ModelOutputValidator {
    private static final Set<String> CATEGORIES = enumNames(NotificationCategory.class);
    private static final Set<String> ACTIONS = enumNames(DecisionAction.class);
    private static final Set<String> RISK_LEVELS = enumNames(RiskLevel.class);
    private static final Set<String> CONFIDENCE_LEVELS = enumNames(ConfidenceLevel.class);
    private static final Set<String> REASON_CODES = Set.of(
            "OTP_PROTECTED", "FINANCE_PROTECTED", "HUMAN_MESSAGE",
            "LOGISTICS", "PROMOTION", "UNKNOWN_PROTECTED");
    private static final Set<String> DAYS = Set.of(
            "MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY", "SUNDAY");

    private static final Set<String> RULE_DRAFT_FIELDS = Set.of(
            "name", "packageNames", "keywords", "categories", "action",
            "priority", "confidence", "requiresConfirmation", "timeWindow", "exceptions");
    private static final Set<String> TIME_WINDOW_FIELDS = Set.of("startMinute", "endMinute", "days");
    private static final Set<String> EXCEPTIONS_FIELDS =
            Set.of("packageNames", "keywords", "categories", "titleKeywords");
    private static final Set<String> CLASSIFICATION_FIELDS =
            Set.of("category", "risk", "confidence", "suggestedAction", "reasonCode");

    /**
     * 校验模型输出是否符合任务类型对应的 Schema；不合法时抛出
     * {@code MODEL_OUTPUT_INVALID}，结果不得进入应用服务或返回给客户端。
     */
    public void validate(ModelTaskType type, JsonNode output) {
        if (output == null || !output.isObject()) {
            throw invalid("模型输出必须是 JSON 对象");
        }
        switch (type) {
            case RULE_COMPILATION -> validateRuleDraft(output);
            case NOTIFICATION_CLASSIFICATION -> validateClassification(output);
        }
    }

    private void validateRuleDraft(JsonNode node) {
        rejectUnknownFields(node, RULE_DRAFT_FIELDS);

        requireText(node, "name", 1, 80);
        requireEnum(node, "action", ACTIONS);
        requireInt(node, "priority", 0, 100);
        requireEnum(node, "confidence", CONFIDENCE_LEVELS);

        JsonNode requiresConfirmation = node.get("requiresConfirmation");
        if (requiresConfirmation == null || !requiresConfirmation.isBoolean() || !requiresConfirmation.booleanValue()) {
            throw invalid("requiresConfirmation 必须为 true，云端不能返回可被直接落库的规则");
        }

        requireUniqueStringArray(node, "packageNames", 200, false, Integer.MAX_VALUE);
        requireUniqueStringArray(node, "keywords", 40, false, 20);
        requireUniqueEnumArray(node, "categories", CATEGORIES, false);

        validateTimeWindow(node.get("timeWindow"));
        validateExceptions(node.get("exceptions"));
    }

    private void validateClassification(JsonNode node) {
        rejectUnknownFields(node, CLASSIFICATION_FIELDS);
        requireEnum(node, "category", CATEGORIES);
        requireEnum(node, "risk", RISK_LEVELS);
        requireEnum(node, "confidence", CONFIDENCE_LEVELS);
        requireEnum(node, "suggestedAction", ACTIONS);
        requireEnum(node, "reasonCode", REASON_CODES);
        String category = node.get("category").asText();
        String reason = node.get("reasonCode").asText();
        RiskLevel risk = RiskLevel.valueOf(node.get("risk").asText());
        boolean mustProtect = "OTP".equals(category) || "FINANCE".equals(category)
                || reason.endsWith("_PROTECTED") || risk == RiskLevel.HIGH || risk == RiskLevel.CRITICAL
                || "LOW".equals(node.get("confidence").asText());
        if (mustProtect && !"PROTECT".equals(node.get("suggestedAction").asText())) {
            throw invalid("受保护分类、受保护原因、高风险或低置信度要求 PROTECT 动作");
        }
    }

    private void validateTimeWindow(JsonNode value) {
        if (value == null || value.isNull()) {
            return; // 可选，schema 允许 null
        }
        if (!value.isObject()) {
            throw invalid("timeWindow 必须是对象或 null");
        }
        rejectUnknownFields(value, TIME_WINDOW_FIELDS);
        requireInt(value, "startMinute", 0, 1439);
        requireInt(value, "endMinute", 0, 1439);
        requireUniqueEnumArray(value, "days", DAYS, false);
        if (value.get("startMinute").intValue() == value.get("endMinute").intValue()) {
            throw invalid("timeWindow 的 startMinute 与 endMinute 不能相等");
        }
    }

    private void validateExceptions(JsonNode value) {
        if (value == null) {
            return; // 可选字段，未提供
        }
        if (!value.isObject()) {
            throw invalid("exceptions 必须是对象");
        }
        rejectUnknownFields(value, EXCEPTIONS_FIELDS);
        requireUniqueStringArray(value, "packageNames", 200, false, Integer.MAX_VALUE);
        requireUniqueStringArray(value, "keywords", 40, false, Integer.MAX_VALUE);
        requireUniqueEnumArray(value, "categories", CATEGORIES, false);
        requireUniqueStringArray(value, "titleKeywords", 40, false, Integer.MAX_VALUE);
    }

    private void rejectUnknownFields(JsonNode node, Set<String> allowed) {
        Iterator<String> fields = node.fieldNames();
        while (fields.hasNext()) {
            String field = fields.next();
            if (!allowed.contains(field)) {
                throw invalid("包含未知字段 " + field);
            }
        }
    }

    private void requireText(JsonNode node, String field, int minLength, int maxLength) {
        JsonNode value = node.get(field);
        if (value == null || !value.isTextual()) {
            throw invalid("字段 " + field + " 缺失或不是字符串");
        }
        int length = value.asText().length();
        if (length < minLength || length > maxLength) {
            throw invalid("字段 " + field + " 长度必须在 " + minLength + " 到 " + maxLength + " 之间");
        }
    }

    private void requireInt(JsonNode node, String field, int min, int max) {
        JsonNode value = node.get(field);
        if (value == null || !value.isIntegralNumber() || !value.canConvertToInt()) {
            throw invalid("字段 " + field + " 缺失、不是整数或超出 int 范围");
        }
        int number = value.intValue();
        if (number < min || number > max) {
            throw invalid("字段 " + field + " 必须在 " + min + " 到 " + max + " 之间");
        }
    }

    private void requireEnum(JsonNode node, String field, Set<String> allowed) {
        JsonNode value = node.get(field);
        if (value == null || !value.isTextual() || !allowed.contains(value.asText())) {
            throw invalid("字段 " + field + " 不在枚举白名单内: " + allowed);
        }
    }

    private void requireUniqueStringArray(
            JsonNode node,
            String field,
            int itemMaxLength,
            boolean required,
            int maxItems
    ) {
        JsonNode value = node.get(field);
        if (value == null) {
            if (required) {
                throw invalid("字段 " + field + " 缺失");
            }
            return;
        }
        // 显式 null 与其他非数组类型都属于非法：schema 只允许数组或字段缺省。
        if (!value.isArray()) {
            throw invalid("字段 " + field + " 必须是数组，不能是 null 或其他类型");
        }
        if (value.size() > maxItems) {
            throw invalid("字段 " + field + " 数量超过上限 " + maxItems);
        }
        Set<String> seen = new HashSet<>();
        for (JsonNode item : value) {
            if (!item.isTextual() || item.asText().isEmpty() || item.asText().length() > itemMaxLength) {
                throw invalid("字段 " + field + " 包含非法字符串元素");
            }
            if (!seen.add(item.asText())) {
                throw invalid("字段 " + field + " 包含重复元素 " + item.asText());
            }
        }
    }

    private void requireUniqueEnumArray(JsonNode node, String field, Set<String> allowed, boolean required) {
        JsonNode value = node.get(field);
        if (value == null) {
            if (required) {
                throw invalid("字段 " + field + " 缺失");
            }
            return;
        }
        // 显式 null 与其他非数组类型都属于非法：schema 只允许数组或字段缺省。
        if (!value.isArray()) {
            throw invalid("字段 " + field + " 必须是数组，不能是 null 或其他类型");
        }
        Set<String> seen = new HashSet<>();
        for (JsonNode item : value) {
            if (!item.isTextual() || !allowed.contains(item.asText())) {
                throw invalid("字段 " + field + " 包含非法枚举值 " + item.asText());
            }
            if (!seen.add(item.asText())) {
                throw invalid("字段 " + field + " 包含重复元素 " + item.asText());
            }
        }
    }

    private static ModelGatewayException invalid(String message) {
        return new ModelGatewayException(ErrorCode.MODEL_OUTPUT_INVALID, "模型输出不符合约束: " + message);
    }

    private static <E extends Enum<E>> Set<String> enumNames(Class<E> enumType) {
        return Arrays.stream(enumType.getEnumConstants())
                .map(Enum::name)
                .collect(Collectors.toUnmodifiableSet());
    }
}
