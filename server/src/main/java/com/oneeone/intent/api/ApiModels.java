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

    public record RuleDraft(
            String name,
            List<String> packageNames,
            List<String> keywords,
            List<NotificationCategory> categories,
            DecisionAction action,
            int priority,
            ConfidenceLevel confidence,
            boolean requiresConfirmation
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
