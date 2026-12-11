package com.oneeone.intent.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.oneeone.intent.api.ApiModels.ConfidenceLevel;
import com.oneeone.intent.api.ApiModels.DecisionAction;
import com.oneeone.intent.api.ApiModels.NotificationCategory;
import com.oneeone.intent.api.ApiModels.RiskLevel;
import com.oneeone.intent.api.ErrorCode;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 模型输出校验器。模型输出先做 JSON 解析，再按任务类型做等价的 Schema 校验：
 * 必填字段、类型、长度、范围与枚举白名单，与 {@code contracts/schemas/rule-draft.schema.json}
 * 及 OpenAPI 中的分类响应约束保持一致。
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
        requireText(node, "name", 1, 80);
        requireEnum(node, "action", ACTIONS);
        requireInt(node, "priority", 0, 100);
        requireEnum(node, "confidence", CONFIDENCE_LEVELS);

        JsonNode requiresConfirmation = node.get("requiresConfirmation");
        if (requiresConfirmation == null || !requiresConfirmation.isBoolean() || !requiresConfirmation.booleanValue()) {
            throw invalid("requiresConfirmation 必须为 true，云端不能返回可被直接落库的规则");
        }

        requireStringArray(node, "packageNames", 200, Integer.MAX_VALUE, false);
        requireStringArray(node, "keywords", 40, 20, false);
        requireEnumArray(node, "categories", CATEGORIES, false);
    }

    private void validateClassification(JsonNode node) {
        requireEnum(node, "category", CATEGORIES);
        requireEnum(node, "risk", RISK_LEVELS);
        requireEnum(node, "confidence", CONFIDENCE_LEVELS);
        requireEnum(node, "suggestedAction", ACTIONS);
        requireEnum(node, "reasonCode", REASON_CODES);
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
        if (value == null || !value.isIntegralNumber()) {
            throw invalid("字段 " + field + " 缺失或不是整数");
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

    private void requireStringArray(
            JsonNode node,
            String field,
            int itemMaxLength,
            int maxItems,
            boolean required
    ) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            if (required) {
                throw invalid("字段 " + field + " 缺失");
            }
            return;
        }
        if (!value.isArray()) {
            throw invalid("字段 " + field + " 必须是数组");
        }
        if (value.size() > maxItems) {
            throw invalid("字段 " + field + " 数量超过上限 " + maxItems);
        }
        for (JsonNode item : value) {
            if (!item.isTextual() || item.asText().isEmpty() || item.asText().length() > itemMaxLength) {
                throw invalid("字段 " + field + " 包含非法字符串元素");
            }
        }
    }

    private void requireEnumArray(JsonNode node, String field, Set<String> allowed, boolean required) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            if (required) {
                throw invalid("字段 " + field + " 缺失");
            }
            return;
        }
        if (!value.isArray()) {
            throw invalid("字段 " + field + " 必须是数组");
        }
        for (JsonNode item : value) {
            if (!item.isTextual() || !allowed.contains(item.asText())) {
                throw invalid("字段 " + field + " 包含非法枚举值");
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
