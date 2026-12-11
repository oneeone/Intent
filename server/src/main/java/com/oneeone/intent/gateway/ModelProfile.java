package com.oneeone.intent.gateway;

/**
 * 模型调用的版本元数据。架构说明要求把模型版本、提示版本和 Schema 版本写入响应，
 * 便于问题复现与回归定位，避免“换了模型却说不清是哪一版”。
 *
 * @param provider      模型供应商标识，如 mock、unavailable。
 * @param modelId       具体模型标识，如 intent-mock-1。
 * @param promptVersion 提示模板版本。
 * @param schemaVersion 输出契约 Schema 版本。
 */
public record ModelProfile(
        String provider,
        String modelId,
        String promptVersion,
        String schemaVersion
) {
    public static final String PROVIDER_MOCK = "mock";
    public static final String PROVIDER_UNAVAILABLE = "unavailable";
    public static final String SCHEMA_VERSION = "1.0";
}
