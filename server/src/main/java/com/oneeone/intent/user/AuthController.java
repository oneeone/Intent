package com.oneeone.intent.user;

import com.oneeone.intent.api.ApiResponse;
import jakarta.validation.Valid;
import org.slf4j.MDC;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static com.oneeone.intent.user.AuthModels.AuthResponse;
import static com.oneeone.intent.user.AuthModels.LoginRequest;
import static com.oneeone.intent.user.AuthModels.RegisterRequest;
import static com.oneeone.intent.user.AuthModels.UserSummary;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService authService;
    private final UserRepository userRepository;

    public AuthController(AuthService authService, UserRepository userRepository) {
        this.authService = authService;
        this.userRepository = userRepository;
    }

    @PostMapping("/register")
    public ApiResponse<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ApiResponse.ok(authService.register(request), currentRequestId());
    }

    @PostMapping("/login")
    public ApiResponse<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.ok(authService.login(request), currentRequestId());
    }

    @GetMapping("/users")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<List<UserSummary>> users() {
        List<UserSummary> users = userRepository.findAll().stream()
                .map(user -> new UserSummary(user.getUsername(), user.getRole().name()))
                .toList();
        return ApiResponse.ok(users, currentRequestId());
    }

    private String currentRequestId() {
        return MDC.get("requestId");
    }
}
