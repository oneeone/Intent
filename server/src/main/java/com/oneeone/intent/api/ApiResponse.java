package com.oneeone.intent.api;

import java.util.Map;

/**
 * 统一 API 响应信封（泛型），所有成功与失败响应都使用同一结构，方便客户端统一解析。
 *
 * <p>字段约定：
 * <ul>
 *   <li>{@code code}：成功固定为 {@link #CODE_OK}，失败为 {@link ErrorCode} 的错误码。</li>
 *   <li>{@code message}：可读描述，成功为“成功”，失败为错误码对应的默认文案或更具体的说明。</li>
 *   <li>{@code requestId}：全链路请求标识，由 {@code X-Request-Id} 传入或服务端生成。</li>
 *   <li>{@code data}：业务数据，仅成功响应存在（Jackson 配置会省略空值）。</li>
 *   <li>{@code retryable}：客户端是否可以安全重试。</li>
 *   <li>{@code schemaVersion}：响应契约版本，用于端云版本演进。</li>
 *   <li>{@code details}：字段级校验详情，仅校验失败等场景存在。</li>
 * </ul>
 *
 * @param <T> 业务数据类型
 */
public record ApiResponse<T>(
        String code,
        String message,
        String requestId,
        T data,
        boolean retryable,
        String schemaVersion,
        Map<String, String> details
) {
    /** 成功码。 */
    public static final String CODE_OK = "OK";
    /** 当前响应契约版本。 */
    public static final String SCHEMA_VERSION = "1.0";
    /** 成功时的默认文案。 */
    public static final String MESSAGE_OK = "成功";

    public static <T> ApiResponse<T> ok(T data, String requestId) {
        return new ApiResponse<>(CODE_OK, MESSAGE_OK, requestId, data, false, SCHEMA_VERSION, null);
    }

    public static <T> ApiResponse<T> error(ErrorCode code, String requestId) {
        return error(code, requestId, null, null);
    }

    public static <T> ApiResponse<T> error(ErrorCode code, String requestId, String message) {
        return error(code, requestId, message, null);
    }

    public static <T> ApiResponse<T> error(
            ErrorCode code,
            String requestId,
            String message,
            Map<String, String> details
    ) {
        String resolvedMessage = message == null || message.isBlank()
                ? code.getDefaultMessage()
                : message;
        return new ApiResponse<>(
                code.getCode(),
                resolvedMessage,
                requestId,
                null,
                code.isRetryable(),
                SCHEMA_VERSION,
                details
        );
    }
}
