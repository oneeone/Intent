package com.oneeone.intent.user;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class AuthModels {
    private AuthModels() {
    }

    public record RegisterRequest(
            @NotBlank(message = "用户名不能为空")
            @Size(min = 3, max = 32, message = "用户名长度需在 3 到 32 之间")
            @Pattern(regexp = "[A-Za-z0-9_.-]+", message = "用户名只能包含字母、数字、点、下划线和连字符")
            String username,
            @NotBlank(message = "密码不能为空")
            @Size(min = 6, max = 72, message = "密码长度需在 6 到 72 之间")
            String password
    ) {
    }

    public record LoginRequest(
            @NotBlank(message = "用户名不能为空") String username,
            @NotBlank(message = "密码不能为空") String password
    ) {
    }

    public record AuthResponse(
            String token,
            String tokenType,
            long expiresIn,
            String username,
            String role
    ) {
    }

    public record UserSummary(String username, String role) {
    }
}
