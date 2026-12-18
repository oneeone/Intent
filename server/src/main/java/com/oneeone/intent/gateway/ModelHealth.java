package com.oneeone.intent.gateway;

/**
 * 模型网关可用性快照，供健康检查使用。健康检查必须如实反映模型不可用，
 * 不得在模型熔断或未接入时仍对外宣称服务完全正常。
 *
 * @param available 当前是否可以正常完成模型调用。
 * @param provider  供应商标识。
 * @param modelId   模型标识，可能为空（未接入时）。
 * @param reason    不可用时的原因说明，可用时为 null。
 */
public record ModelHealth(boolean available, String provider, String modelId, String reason) {
    public static ModelHealth up(String provider, String modelId) {
        return new ModelHealth(true, provider, modelId, null);
    }

    public static ModelHealth down(String provider, String modelId, String reason) {
        return new ModelHealth(false, provider, modelId, reason);
    }
}
