# Intent 后端

后端提供规则编译、疑难通知分类和健康检查。当前实现使用确定性 Mock，便于 Android 在没有模型密钥时联调；后续接入真实模型时必须保持 OpenAPI 响应结构和本地最终裁决边界不变。

## 响应信封

所有接口统一返回泛型信封 `ApiResponse<T>`，成功与失败结构一致，方便客户端统一解析：

```json
{
  "code": "OK",
  "message": "成功",
  "requestId": "8f2c...",
  "data": { "...": "业务数据" },
  "retryable": false,
  "schemaVersion": "1.0"
}
```

- 成功：`code = "OK"`，业务数据在 `data` 中。
- 失败：`code` 为错误码（见 `ErrorCode` 与 `contracts/openapi/intent-api.yaml`），`data` 省略，校验失败时补充 `details`。

完整接口与错误码见 [`../contracts/openapi/intent-api.yaml`](../contracts/openapi/intent-api.yaml)。

## 运行

```bash
./mvnw spring-boot:run
```

默认端口为 `8080`，运行环境为 `mock`。所有响应都包含 `X-Request-Id`，日志不得记录真实通知正文。

## 测试

```bash
./mvnw verify
```

## 模型网关（ModelGateway）

规则编译与通知分类不再直接写死判定逻辑，而是统一通过 `ModelGateway`（`com.oneeone.intent.gateway`）调用模型。业务层只依赖该端口，具体模型供应商隔离在基础设施层，支持可替换实现：

- `MockModelGateway`：首个接入的模型，确定性返回固定结构输出，无需任何密钥，供客户端联调与降级。
- `UnavailableModelGateway` 在 Mock 关闭且本机接入未启用时返回 `SERVICE_UNAVAILABLE`。
- `LocalModelGateway` 只调用指定端口的本机模型服务。使用方法见[本机模型联调](LOCAL_MODEL.md)。
- `CircuitBreakerModelGateway`：外层熔断装饰器，连续失败达到阈值后进入熔断，冷却期内直接返回 `SERVICE_UNAVAILABLE`。

每次模型输出都会先经过 `ModelOutputValidator` 做 JSON 解析、必填字段、类型、长度、范围与枚举白名单校验（与 `contracts/schemas/rule-draft.schema.json` 及 OpenAPI 约束一致），非法结果映射为 `MODEL_OUTPUT_INVALID`。响应 `data` 中额外携带 `modelProfile`（模型/提示/Schema 版本）用于问题复现。

当 `intent.mock-mode=true` 时始终使用 Mock。只有关闭 Mock 且明确配置本机服务才调用本机模型。熔断阈值与冷却时间通过 `intent.model.circuit-breaker-*` 配置。健康检查 `GET /api/v1/health` 会反映模型可用性：模型不可用时 `status` 返回 `DEGRADED`。

## 接入真实模型前的门槛

- 输入先完成脱敏和长度限制。
- 模型输出经过 JSON Schema、枚举和风险校验。
- 超时、非法输出和低置信度返回安全建议。
- Android 仍通过本地 `RiskGuard` 决定最终动作。

### 模型请求预算

规则编译和通知分类各有一个进程内令牌桶。每个桶默认容量 10，每秒补充 2 个令牌。容量至少为 1，补充速率必须为正。HTTP 429 返回 RATE_LIMITED 和 Retry-After（等待秒数，向上取整）。同一接口的用户共享额度。

单次模型等待预算由 `intent.model.timeout-ms` 控制（环境变量 `INTENT_MODEL_TIMEOUT_MS`，默认 1500 毫秒）。超时会请求中断，本机模型接入同时设置连接和读取超时。缓存默认保留 60 秒，最多 256 项，满时先清理过期项，再淘汰最久未访问的结果。

[D-W3-01 模型评测结果与复测方法](MODEL_EVALUATION.md)

第三周本机演示、版本与回归步骤见 [LOCAL_DEMO.md](LOCAL_DEMO.md)。
