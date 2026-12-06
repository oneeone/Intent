package com.oneeone.intent.service;

import org.springframework.stereotype.Service;

import java.util.Locale;

import static com.oneeone.intent.api.ApiModels.*;

@Service
public class ClassificationService {
    public ClassificationResponse classify(ClassifyNotificationRequest request) {
        String text = ((request.title() == null ? "" : request.title()) + " "
                + (request.content() == null ? "" : request.content())).toLowerCase(Locale.ROOT);

        if (containsAny(text, "[otp]", "验证码", "动态码")) {
            return response(NotificationCategory.OTP, RiskLevel.HIGH, ConfidenceLevel.HIGH,
                    DecisionAction.PROTECT, "OTP_PROTECTED");
        }
        if (containsAny(text, "[amount]", "支付", "银行卡", "扣款", "退款", "转账")) {
            return response(NotificationCategory.FINANCE, RiskLevel.CRITICAL, ConfidenceLevel.HIGH,
                    DecisionAction.PROTECT, "FINANCE_PROTECTED");
        }
        if (containsAny(text, "聊天", "消息", "联系人")) {
            return response(NotificationCategory.HUMAN_MESSAGE, RiskLevel.LOW, ConfidenceLevel.MEDIUM,
                    DecisionAction.ALERT, "HUMAN_MESSAGE");
        }
        if (containsAny(text, "快递", "物流", "包裹", "配送")) {
            return response(NotificationCategory.LOGISTICS, RiskLevel.LOW, ConfidenceLevel.HIGH,
                    DecisionAction.ARCHIVE, "LOGISTICS");
        }
        if (containsAny(text, "促销", "广告", "优惠", "折扣")) {
            return response(NotificationCategory.PROMOTION, RiskLevel.LOW, ConfidenceLevel.MEDIUM,
                    DecisionAction.ARCHIVE, "PROMOTION");
        }
        return response(NotificationCategory.UNKNOWN, RiskLevel.MEDIUM, ConfidenceLevel.LOW,
                DecisionAction.PROTECT, "UNKNOWN_PROTECTED");
    }

    private ClassificationResponse response(
            NotificationCategory category,
            RiskLevel risk,
            ConfidenceLevel confidence,
            DecisionAction action,
            String reasonCode
    ) {
        return new ClassificationResponse(category, risk, confidence, action, reasonCode);
    }

    private boolean containsAny(String text, String... candidates) {
        for (String candidate : candidates) {
            if (text.contains(candidate)) return true;
        }
        return false;
    }
}
