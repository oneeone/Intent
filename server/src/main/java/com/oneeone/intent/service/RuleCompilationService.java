package com.oneeone.intent.service;

import org.slf4j.MDC;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;

import static com.oneeone.intent.api.ApiModels.*;

@Service
public class RuleCompilationService {
    public RuleDraftResponse compile(CompileRuleRequest request) {
        String normalized = request.text().toLowerCase(Locale.ROOT);
        DecisionAction action = containsAny(normalized, "提醒", "重要", "不要错过")
                ? DecisionAction.ALERT
                : DecisionAction.ARCHIVE;
        NotificationCategory category = detectCategory(normalized);
        String keyword = extractSafeKeyword(normalized);

        RuleDraft draft = new RuleDraft(
                "待确认规则",
                List.of(),
                keyword.isBlank() ? List.of() : List.of(keyword),
                category == NotificationCategory.UNKNOWN ? List.of() : List.of(category),
                action,
                action == DecisionAction.ALERT ? 80 : 50,
                ConfidenceLevel.MEDIUM,
                true
        );

        return new RuleDraftResponse(
                currentRequestId(),
                draft,
                List.of("当前为确定性 Mock 结果，保存前必须由用户确认")
        );
    }

    private NotificationCategory detectCategory(String text) {
        if (containsAny(text, "验证码", "otp")) return NotificationCategory.OTP;
        if (containsAny(text, "支付", "银行卡", "金额")) return NotificationCategory.FINANCE;
        if (containsAny(text, "快递", "物流", "包裹")) return NotificationCategory.LOGISTICS;
        if (containsAny(text, "促销", "广告", "优惠")) return NotificationCategory.PROMOTION;
        if (containsAny(text, "聊天", "消息", "联系人")) return NotificationCategory.HUMAN_MESSAGE;
        return NotificationCategory.UNKNOWN;
    }

    private String extractSafeKeyword(String text) {
        return List.of("验证码", "快递", "物流", "包裹", "促销", "广告", "优惠")
                .stream()
                .filter(text::contains)
                .findFirst()
                .orElse("");
    }

    private boolean containsAny(String text, String... candidates) {
        for (String candidate : candidates) {
            if (text.contains(candidate)) return true;
        }
        return false;
    }

    private String currentRequestId() {
        return MDC.get("requestId");
    }
}
