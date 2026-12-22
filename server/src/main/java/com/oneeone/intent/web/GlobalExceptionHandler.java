package com.oneeone.intent.web;

import com.oneeone.intent.api.ApiResponse;
import com.oneeone.intent.api.ErrorCode;
import com.oneeone.intent.gateway.ModelGatewayException;
import com.oneeone.intent.user.InvalidCredentialsException;
import com.oneeone.intent.user.UserAlreadyExistsException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * 让 Spring Security 的方法级鉴权异常（@PreAuthorize）重新抛出，
     * 由 ExceptionTranslationFilter 交给 RestAccessDeniedHandler 返回 403，
     * 而不是被下面的兜底 Exception 处理器吞成 500。
     */
    @ExceptionHandler(AccessDeniedException.class)
    public void accessDenied(AccessDeniedException exception) throws AccessDeniedException {
        throw exception;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> validation(MethodArgumentNotValidException exception) {
        Map<String, String> details = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors()
                .forEach(error -> details.putIfAbsent(error.getField(), error.getDefaultMessage()));
        return build(ErrorCode.VALIDATION_ERROR, null, details);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> unreadableBody(HttpMessageNotReadableException exception) {
        return build(ErrorCode.VALIDATION_ERROR, "请求体不是合法的 JSON", null);
    }

    @ExceptionHandler(UserAlreadyExistsException.class)
    public ResponseEntity<ApiResponse<Void>> userAlreadyExists(UserAlreadyExistsException exception) {
        return build(ErrorCode.USER_ALREADY_EXISTS, exception.getMessage(), null);
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<ApiResponse<Void>> invalidCredentials(InvalidCredentialsException exception) {
        return build(ErrorCode.INVALID_CREDENTIALS, exception.getMessage(), null);
    }

    @ExceptionHandler(ModelGatewayException.class)
    public ResponseEntity<ApiResponse<Void>> modelGateway(ModelGatewayException exception) {
        log.warn("模型网关异常 requestId={} code={}", MDC.get("requestId"), exception.getErrorCode());
        // 供应商异常可能包含输入正文，只返回错误码对应的固定文案。
        return build(exception.getErrorCode(), null, null);
    }

    @ExceptionHandler(RateLimitExceededException.class)
    public ResponseEntity<ApiResponse<Void>> rateLimited(RateLimitExceededException exception) {
        log.warn("请求被限流 requestId={}", MDC.get("requestId"));
        ErrorCode code = ErrorCode.RATE_LIMITED;
        return ResponseEntity.status(code.getHttpStatus())
                .header("Retry-After", Long.toString(exception.retryAfterSeconds()))
                .body(ApiResponse.error(code, MDC.get("requestId"), exception.getMessage(), null));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> unexpected(Exception exception) {
        log.error("未预期异常 requestId={} type={}", MDC.get("requestId"), exception.getClass().getName());
        return build(ErrorCode.INTERNAL_ERROR, null, null);
    }

    private ResponseEntity<ApiResponse<Void>> build(
            ErrorCode code,
            String message,
            Map<String, String> details
    ) {
        ApiResponse<Void> body = ApiResponse.error(code, MDC.get("requestId"), message, details);
        return ResponseEntity.status(code.getHttpStatus()).body(body);
    }
}
