package com.oneeone.intent.gateway;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 一次模型调用的结果。{@code output} 是模型返回的原始 JSON，
 * 尚未经过 {@link ModelOutputValidator} 校验，应用层必须校验后再使用。
 *
 * @param output   模型原始输出（JSON）。
 * @param profile  本次调用实际使用的模型/提示/Schema 版本。
 * @param latencyMs 调用耗时（毫秒），用于指标统计。
 */
public record ModelResult(JsonNode output, ModelProfile profile, long latencyMs) {
}
