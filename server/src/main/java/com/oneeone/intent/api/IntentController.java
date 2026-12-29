package com.oneeone.intent.api;

import com.oneeone.intent.gateway.ModelGateway;
import com.oneeone.intent.gateway.ModelHealth;
import com.oneeone.intent.service.ClassificationService;
import com.oneeone.intent.service.RuleCompilationService;
import com.oneeone.intent.web.RateLimitExceededException;
import com.oneeone.intent.web.TokenBucketRateLimiter;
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
    private final ModelGateway modelGateway;
    private final TokenBucketRateLimiter rateLimiter;
    private final boolean mockMode;

    public IntentController(
            RuleCompilationService ruleCompilationService,
            ClassificationService classificationService,
            ModelGateway modelGateway,
            TokenBucketRateLimiter rateLimiter,
            @Value("${intent.mock-mode:true}") boolean mockMode
    ) {
        this.ruleCompilationService = ruleCompilationService;
        this.classificationService = classificationService;
        this.modelGateway = modelGateway;
        this.rateLimiter = rateLimiter;
        this.mockMode = mockMode;
    }

    @GetMapping("/health")
    public ApiResponse<HealthResponse> health() {
        ModelHealth modelHealth = modelGateway.health();
        String status = modelHealth.available() ? "UP" : "DEGRADED";
        HealthResponse health = new HealthResponse(status, "intent-server", "0.1.0", mockMode);
        return ApiResponse.ok(health, currentRequestId());
    }

    @PostMapping("/rules/compile")
    public ApiResponse<RuleDraftResponse> compileRule(@Valid @RequestBody CompileRuleRequest request) {
        acquireToken();
        return ApiResponse.ok(ruleCompilationService.compile(request), currentRequestId());
    }

    @PostMapping("/notifications/classify")
    public ApiResponse<ClassificationResponse> classify(
            @Valid @RequestBody ClassifyNotificationRequest request
    ) {
        acquireToken();
        return ApiResponse.ok(classificationService.classify(request), currentRequestId());
    }

    private void acquireToken() {
        if (!rateLimiter.tryAcquire()) {
            throw new RateLimitExceededException("请求过于频繁，请稍后按 Retry-After 重试");
        }
    }

    private String currentRequestId() {
        return MDC.get("requestId");
    }
}
