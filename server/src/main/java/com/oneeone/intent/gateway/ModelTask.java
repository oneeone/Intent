package com.oneeone.intent.gateway;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 一次模型调用的输入。{@code input} 是任务相关的、已经脱敏的最小化字段，
 * 由应用层在调用网关前组装。网关及其实现不得反向依赖调用方的领域对象。
 *
 * @param type      任务类型，决定输出 Schema 与校验规则。
 * @param input     任务输入（JSON），字段受任务类型约束。
 * @param requestId 全链路请求标识，用于日志与问题定位，不包含个人信息。
 */
public record ModelTask(ModelTaskType type, JsonNode input, String requestId) {
}
