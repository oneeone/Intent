package com.oneeone.intent.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.oneeone.intent.gateway.ModelGateway;
import com.oneeone.intent.gateway.ModelOutputValidator;
import com.oneeone.intent.gateway.ModelProfile;
import com.oneeone.intent.gateway.ModelResult;
import com.oneeone.intent.gateway.ModelTask;
import com.oneeone.intent.gateway.ModelTaskType;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

import static com.oneeone.intent.api.ApiModels.*;

/**
 * 规则编译应用服务：组装脱敏输入，通过 {@link ModelGateway} 调用模型，
 * 校验模型输出后映射为受约束的 {@link RuleDraft}。模型返回的草案必须由用户在端侧确认，
 * 服务端不会返回可直接落库的规则。
 */
@Service
public class RuleCompilationService {
    private final ModelGateway modelGateway;
    private final ModelOutputValidator validator;
    private final ObjectMapper objectMapper;

    public RuleCompilationService(
            ModelGateway modelGateway,
            ModelOutputValidator validator,
            ObjectMapper objectMapper
    ) {
        this.modelGateway = modelGateway;
        this.validator = validator;
        this.objectMapper = objectMapper;
    }

    public RuleDraftResponse compile(CompileRuleRequest request) {
        ObjectNode input = objectMapper.createObjectNode();
        input.put("text", request.text());
        input.put("locale", request.locale());

        ModelResult result = modelGateway.complete(
                new ModelTask(ModelTaskType.RULE_COMPILATION, input, currentRequestId()));
        validator.validate(ModelTaskType.RULE_COMPILATION, result.output());

        JsonNode draft = result.output();
        RuleDraft ruleDraft = new RuleDraft(
                draft.path("name").asText(),
                toStringList(draft.path("packageNames")),
                toStringList(draft.path("keywords")),
                toCategoryList(draft.path("categories")),
                DecisionAction.valueOf(draft.path("action").asText()),
                draft.path("priority").asInt(),
                ConfidenceLevel.valueOf(draft.path("confidence").asText()),
                draft.path("requiresConfirmation").asBoolean(),
                toTimeWindow(draft.get("timeWindow")),
                toExceptions(draft.get("exceptions"))
        );

        return new RuleDraftResponse(
                ruleDraft,
                List.of(result.profile() != null && ModelProfile.PROVIDER_MOCK.equals(result.profile().provider())
                        ? "当前为确定性 Mock 结果，保存前必须由用户确认"
                        : "模型生成的草案可能有误，请核对条件和动作后确认保存"),
                result.profile()
        );
    }

    private List<String> toStringList(JsonNode node) {
        List<String> values = new ArrayList<>();
        if (node != null && node.isArray()) {
            node.forEach(item -> values.add(item.asText()));
        }
        return List.copyOf(values);
    }

    private List<NotificationCategory> toCategoryList(JsonNode node) {
        List<NotificationCategory> values = new ArrayList<>();
        if (node != null && node.isArray()) {
            node.forEach(item -> values.add(NotificationCategory.valueOf(item.asText())));
        }
        return List.copyOf(values);
    }

    private TimeWindow toTimeWindow(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        return new TimeWindow(
                node.path("startMinute").asInt(),
                node.path("endMinute").asInt(),
                toStringList(node.path("days"))
        );
    }

    private RuleExceptions toExceptions(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        return new RuleExceptions(
                toStringList(node.path("packageNames")),
                toStringList(node.path("keywords")),
                toCategoryList(node.path("categories")),
                toStringList(node.path("titleKeywords"))
        );
    }

    private String currentRequestId() {
        return MDC.get("requestId");
    }
}
