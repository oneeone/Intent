package com.oneeone.intent.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.oneeone.intent.gateway.ModelGateway;
import com.oneeone.intent.gateway.ModelOutputValidator;
import com.oneeone.intent.gateway.ModelResult;
import com.oneeone.intent.gateway.ModelTask;
import com.oneeone.intent.gateway.ModelTaskType;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;

import static com.oneeone.intent.api.ApiModels.*;

/**
 * 通知分类应用服务：组装端侧已脱敏的通知字段，通过 {@link ModelGateway} 调用模型，
 * 校验输出后返回受约束的分类候选。返回的是“建议”，最终动作仍由客户端本地安全策略裁决。
 */
@Service
public class ClassificationService {
    private final ModelGateway modelGateway;
    private final ModelOutputValidator validator;
    private final ObjectMapper objectMapper;

    public ClassificationService(
            ModelGateway modelGateway,
            ModelOutputValidator validator,
            ObjectMapper objectMapper
    ) {
        this.modelGateway = modelGateway;
        this.validator = validator;
        this.objectMapper = objectMapper;
    }

    public ClassificationResponse classify(ClassifyNotificationRequest request) {
        ObjectNode input = objectMapper.createObjectNode();
        input.put("eventId", request.eventId());
        input.put("packageName", request.packageName());
        if (request.title() != null) {
            input.put("title", request.title());
        }
        if (request.content() != null) {
            input.put("content", request.content());
        }
        if (request.channelId() != null) {
            input.put("channelId", request.channelId());
        }

        ModelResult result = modelGateway.complete(
                new ModelTask(ModelTaskType.NOTIFICATION_CLASSIFICATION, input, currentRequestId()));
        validator.validate(ModelTaskType.NOTIFICATION_CLASSIFICATION, result.output());

        JsonNode out = result.output();
        return new ClassificationResponse(
                NotificationCategory.valueOf(out.path("category").asText()),
                RiskLevel.valueOf(out.path("risk").asText()),
                ConfidenceLevel.valueOf(out.path("confidence").asText()),
                DecisionAction.valueOf(out.path("suggestedAction").asText()),
                out.path("reasonCode").asText(),
                result.profile()
        );
    }

    private String currentRequestId() {
        return MDC.get("requestId");
    }
}
