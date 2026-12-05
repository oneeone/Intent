package com.oneeone.intent.api;

import org.springframework.http.HttpStatus;

/**
 * 后端统一错误码。集中维护错误码、HTTP 状态、默认文案与是否可重试，
 * 避免在各处理器中散落字符串字面量。
 *
 * <p>说明：当前已实现并冻结的错误码为 VALIDATION_ERROR、UNAUTHORIZED、
 * INVALID_CREDENTIALS、FORBIDDEN、USER_ALREADY_EXISTS。其余错误码用于接入真实模型、
 * 限流与脱敏校验后的降级路径，属契约预留，客户端应按此清单实现兜底处理。
 */
public enum ErrorCode {
    VALIDATION_ERROR(HttpStatus.BAD_REQUEST, false, "请求字段未通过校验"),

    /** 鉴权缺失或令牌失效（概要设计中的 AUTH_REQUIRED 与此等价，当前实现统一使用 UNAUTHORIZED）。 */
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, false, "未认证或令牌无效，请先登录"),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, false, "用户名或密码错误"),
    FORBIDDEN(HttpStatus.FORBIDDEN, false, "没有权限访问该资源"),
    USER_ALREADY_EXISTS(HttpStatus.CONFLICT, false, "用户名已存在"),

    /** 请求过于频繁；客户端应按 Retry-After 延迟，通知主链路直接本地保护。 */
    RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, true, "请求过于频繁，请稍后再试"),
    /** 分类请求内容超过长度预算。 */
    CONTENT_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, false, "请求内容过大"),
    /** 规则表达为空、超长或包含非法内容。 */
    RULE_EXPRESSION_INVALID(HttpStatus.BAD_REQUEST, false, "规则表达无效"),
    /** 请求包含禁止上传的未脱敏敏感字段。 */
    REDACTION_REQUIRED(HttpStatus.UNPROCESSABLE_ENTITY, false, "请求包含禁止上传的敏感字段"),
    /** 客户端契约版本不受服务端支持。 */
    SCHEMA_UNSUPPORTED(HttpStatus.UNPROCESSABLE_ENTITY, false, "客户端契约版本不受支持"),
    /** 模型未在预算时间内返回。 */
    MODEL_TIMEOUT(HttpStatus.GATEWAY_TIMEOUT, true, "模型未在预算时间内返回"),
    /** 模型输出不符合 JSON Schema 或枚举白名单。 */
    MODEL_OUTPUT_INVALID(HttpStatus.BAD_GATEWAY, true, "模型输出不符合约束"),
    /** 依赖服务不可用或熔断。 */
    SERVICE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, true, "依赖服务不可用"),
    /** 未预期的内部错误。 */
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, false, "服务内部错误");

    private final HttpStatus httpStatus;
    private final boolean retryable;
    private final String defaultMessage;

    ErrorCode(HttpStatus httpStatus, boolean retryable, String defaultMessage) {
        this.httpStatus = httpStatus;
        this.retryable = retryable;
        this.defaultMessage = defaultMessage;
    }

    public String getCode() {
        return name();
    }

    public HttpStatus getHttpStatus() {
        return httpStatus;
    }

    public boolean isRetryable() {
        return retryable;
    }

    public String getDefaultMessage() {
        return defaultMessage;
    }
}
