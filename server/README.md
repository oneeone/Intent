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

## 接入真实模型前的门槛

- 输入先完成脱敏和长度限制。
- 模型输出经过 JSON Schema、枚举和风险校验。
- 超时、非法输出和低置信度返回安全建议。
- Android 仍通过本地 `RiskGuard` 决定最终动作。
