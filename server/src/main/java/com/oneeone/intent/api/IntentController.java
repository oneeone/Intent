package com.oneeone.intent.api;

import com.oneeone.intent.service.ClassificationService;
import com.oneeone.intent.service.RuleCompilationService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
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
    public HealthResponse health() {
        return new HealthResponse("UP", "intent-server", "0.1.0", mockMode);
    }

    @PostMapping("/rules/compile")
    public ResponseEntity<RuleDraftResponse> compileRule(@Valid @RequestBody CompileRuleRequest request) {
        return ResponseEntity.ok(ruleCompilationService.compile(request));
    }

    @PostMapping("/notifications/classify")
    public ResponseEntity<ClassificationResponse> classify(
            @Valid @RequestBody ClassifyNotificationRequest request
    ) {
        return ResponseEntity.ok(classificationService.classify(request));
    }
}
