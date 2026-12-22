package com.oneeone.intent.api;

import com.oneeone.intent.gateway.ModelProfile;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class ApiModels {
    private ApiModels() {
    }

    public enum DecisionAction { PROTECT, ALERT, SILENCE, ARCHIVE, DEFER }
    public enum NotificationCategory { OTP, FINANCE, HUMAN_MESSAGE, LOGISTICS, PROMOTION, SYSTEM, UNKNOWN }
    public enum RiskLevel { LOW, MEDIUM, HIGH, CRITICAL }
    public enum ConfidenceLevel { LOW, MEDIUM, HIGH }

    public record HealthResponse(String status, String service, String version, boolean mockMode) {
    }

    public record CompileRuleRequest(
            @NotBlank @Size(max = 500) String text,
            @NotBlank @Size(max = 20) String locale
    ) {
    }

    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    public record RuleDraft(
            String name,
            List<String> packageNames,
            List<String> keywords,
            List<NotificationCategory> categories,
            DecisionAction action,
            int priority,
            ConfidenceLevel confidence,
            boolean requiresConfirmation,
            TimeWindow timeWindow,
            RuleExceptions exceptions
    ) {
    }

    /**
     * 规则生效的时间窗口。{@code startMinute}/{@code endMinute} 是当日分钟数（0..1439），
     * {@code endMinute} 小于 {@code startMinute} 表示跨午夜。{@code days} 为空表示每天。
     */
    public record TimeWindow(
            int startMinute,
            int endMinute,
            List<String> days
    ) {
    }

    /**
     * 规则的排除条件，命中任一项时该规则不生效，例外优先于普通条件。
     */
    public record RuleExceptions(
            List<String> packageNames,
            List<String> keywords,
            List<NotificationCategory> categories,
            List<String> titleKeywords
    ) {
    }

    public record RuleDraftResponse(
            RuleDraft draft,
            List<String> warnings,
            ModelProfile modelProfile
    ) {
    }

    public record ClassifyNotificationRequest(
            @NotBlank @Size(max = 64) String eventId,
            @NotBlank @Size(max = 200) String packageName,
            @Size(max = 120) String title,
            @Size(max = 500) String content,
            @Size(max = 100) String channelId
    ) {
    }

    public record ClassificationResponse(
            NotificationCategory category,
            RiskLevel risk,
            ConfidenceLevel confidence,
            DecisionAction suggestedAction,
            String reasonCode,
            ModelProfile modelProfile
    ) {
    }
}
