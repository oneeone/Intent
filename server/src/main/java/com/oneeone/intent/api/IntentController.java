package com.oneeone.intent.api;

import com.oneeone.intent.service.ClassificationService;
import com.oneeone.intent.service.RuleCompilationService;
import jakarta.validation.Valid;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.oneeone.intent.api.ApiModels.*;

@RestController
@RequestMapping("/api/v1")
public class IntentController {
    private final RuleCompilationService ruleCompilationService;
    private final ClassificationService classificationService;
    private final boolean mockMode;

    public IntentController(
            RuleCompilationService ruleCompilationService,
            ClassificationService classificationService,
            @Value("${intent.mock-mode:true}") boolean mockMode
    ) {
        this.ruleCompilationService = ruleCompilationService;
        this.classificationService = classificationService;
        this.mockMode = mockMode;
    }

    @GetMapping("/health")
    public ApiResponse<HealthResponse> health() {
        HealthResponse health = new HealthResponse("UP", "intent-server", "0.1.0", mockMode);
        return ApiResponse.ok(health, currentRequestId());
    }

    @PostMapping("/rules/compile")
    public ApiResponse<RuleDraftResponse> compileRule(@Valid @RequestBody CompileRuleRequest request) {
        return ApiResponse.ok(ruleCompilationService.compile(request), currentRequestId());
    }

    @PostMapping("/notifications/classify")
    public ApiResponse<ClassificationResponse> classify(
            @Valid @RequestBody ClassifyNotificationRequest request
    ) {
        return ApiResponse.ok(classificationService.classify(request), currentRequestId());
    }

    private String currentRequestId() {
        return MDC.get("requestId");
    }
}
