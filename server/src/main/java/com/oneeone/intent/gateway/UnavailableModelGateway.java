package com.oneeone.intent.gateway;

import com.oneeone.intent.api.ErrorCode;

/**
 * 不可用模型实现。当真实模型尚未接入、被管理员关闭或熔断时使用，
 * 所有调用统一映射为 {@link ErrorCode#SERVICE_UNAVAILABLE}，健康检查标记为不可用。
 *
 * <p>该实现保证“云端失败不阻塞本地核心链路”的边界：服务端明确返回可重试错误，
 * 由客户端按通知分类默认保护、规则编译保留输入的方式降级，而不会伪造一个成功结果。
 */
public class UnavailableModelGateway implements ModelGateway {
    private final String reason;

    public UnavailableModelGateway(String reason) {
        this.reason = reason;
    }

    @Override
    public ModelResult complete(ModelTask task) {
        throw new ModelGatewayException(
                ErrorCode.SERVICE_UNAVAILABLE,
                "模型服务不可用：" + reason);
    }

    @Override
    public ModelHealth health() {
        return ModelHealth.down(ModelProfile.PROVIDER_UNAVAILABLE, null, reason);
    }
}
