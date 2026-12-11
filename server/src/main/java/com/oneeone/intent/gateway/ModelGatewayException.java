package com.oneeone.intent.gateway;

import com.oneeone.intent.api.ErrorCode;

/**
 * 模型网关统一异常，携带固定的 {@link ErrorCode}，由全局异常处理器映射为稳定的
 * 错误响应（HTTP 状态、错误码与是否可重试）。业务层不需要为每种模型失败单独写处理逻辑。
 */
public class ModelGatewayException extends RuntimeException {
    private final ErrorCode errorCode;

    public ModelGatewayException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public ModelGatewayException(ErrorCode errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }
}
