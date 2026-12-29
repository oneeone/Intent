package com.oneeone.intent.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Locale;

/**
 * 首个接入的模型：确定性 Mock 模型。它不依赖任何外部模型供应商或密钥，输入与输出
 * 都与真实模型保持一致的结构与枚举，便于客户端在没有模型密钥时联调，并作为后续
 * 真实模型的降级实现。
 *
 * <p>输出内容为固定规则（关键词 → 分类/动作），不涉及真实模型推理，也不保存或上传任何
 * 用户输入。模型标识与提示版本在 {@link #PROFILE} 中固定，用于响应元数据与评测复现。
 */
public class MockModelGateway implements ModelGateway {
    private static final Logger log = LoggerFactory.getLogger(MockModelGateway.class);
    private static final ModelProfile PROFILE =
            new ModelProfile(ModelProfile.PROVIDER_MOCK, "intent-mock-1", "prompt-v1", ModelProfile.SCHEMA_VERSION);

    private final ObjectMapper objectMapper;

    public MockModelGateway(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public ModelResult complete(ModelTask task) {
        long start = System.nanoTime();
        JsonNode output = switch (task.type()) {
            case RULE_COMPILATION -> compileRule(task.input());
            case NOTIFICATION_CLASSIFICATION -> classify(task.input());
        };
        long latencyMs = (System.nanoTime() - start) / 1_000_000;
        log.debug("Mock 模型完成 requestId={} task={} latencyMs={}", task.requestId(), task.type(), latencyMs);
        return new ModelResult(output, PROFILE, latencyMs);
    }

    @Override
    public ModelHealth health() {
        return ModelHealth.up(PROFILE.provider(), PROFILE.modelId());
    }

    private JsonNode compileRule(JsonNode input) {
        String text = input.path("text").asText("").toLowerCase(Locale.ROOT);
        boolean important = containsAny(text, "提醒", "重要", "不要错过");
        String action = important ? "ALERT" : "ARCHIVE";
        String category = detectCategory(text);
        String keyword = extractKeyword(text);

        ObjectNode node = objectMapper.createObjectNode();
        node.put("name", "待确认规则");
        node.putArray("packageNames");
        ArrayNode keywords = node.putArray("keywords");
        if (!keyword.isBlank()) {
            keywords.add(keyword);
        }
        ArrayNode categories = node.putArray("categories");
        if (!"UNKNOWN".equals(category)) {
            categories.add(category);
        }
        node.put("action", action);
        node.put("priority", important ? 80 : 50);
        node.put("confidence", "MEDIUM");
        node.put("requiresConfirmation", true);
        return node;
    }

    private JsonNode classify(JsonNode input) {
        String text = (input.path("title").asText("") + " " + input.path("content").asText(""))
                .toLowerCase(Locale.ROOT);

        if (containsAny(text, "[otp]", "验证码", "动态码", "一次性密码", "动态口令")) {
            return classification("OTP", "HIGH", "HIGH", "PROTECT", "OTP_PROTECTED");
        }
        if (containsAny(text, "[amount]", "[bank_card]", "支付", "银行卡", "扣款", "退款", "转账", "余额变动", "账户扣费")) {
            return classification("FINANCE", "CRITICAL", "HIGH", "PROTECT", "FINANCE_PROTECTED");
        }
        if (containsAny(text, "快递", "物流", "包裹", "配送")) {
            return classification("LOGISTICS", "LOW", "HIGH", "ARCHIVE", "LOGISTICS");
        }
        if (containsAny(text, "促销", "广告", "优惠", "折扣")) {
            return classification("PROMOTION", "LOW", "MEDIUM", "ARCHIVE", "PROMOTION");
        }
        // 真人消息放在物流/促销之后，关键词收窄，避免「物流消息」「优惠消息」被误判为 ALERT。
        if (containsAny(text, "私聊", "聊天记录", "对方", "回复我")) {
            return classification("HUMAN_MESSAGE", "LOW", "MEDIUM", "ALERT", "HUMAN_MESSAGE");
        }
        return classification("UNKNOWN", "MEDIUM", "LOW", "PROTECT", "UNKNOWN_PROTECTED");
    }

    private JsonNode classification(
            String category,
            String risk,
            String confidence,
            String suggestedAction,
            String reasonCode
    ) {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("category", category);
        node.put("risk", risk);
        node.put("confidence", confidence);
        node.put("suggestedAction", suggestedAction);
        node.put("reasonCode", reasonCode);
        return node;
    }

    private String detectCategory(String text) {
        if (containsAny(text, "验证码", "otp", "动态码", "一次性密码", "动态口令")) return "OTP";
        if (containsAny(text, "支付", "银行卡", "金额", "退款", "转账", "扣款", "余额变动", "账户扣费")) return "FINANCE";
        if (containsAny(text, "快递", "物流", "包裹")) return "LOGISTICS";
        if (containsAny(text, "促销", "广告", "优惠")) return "PROMOTION";
        if (containsAny(text, "私聊", "聊天记录", "对方", "回复我")) return "HUMAN_MESSAGE";
        return "UNKNOWN";
    }

    private String extractKeyword(String text) {
        return List.of("验证码", "快递", "物流", "包裹", "促销", "广告", "优惠")
                .stream()
                .filter(text::contains)
                .findFirst()
                .orElse("");
    }

    private boolean containsAny(String text, String... candidates) {
        for (String candidate : candidates) {
            if (text.contains(candidate)) {
                return true;
            }
        }
        return false;
    }
}
