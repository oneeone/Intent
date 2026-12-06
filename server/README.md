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

## 生产环境配置

生产环境通过 `SPRING_PROFILES_ACTIVE=prod` 激活 `application-prod.yml`，安全要求与本地开发不同：

- `JWT_SECRET` 必须显式提供（无默认值，漏配即启动失败），长度至少 256 位。
- 内置账号不提供默认值；仅在显式设置 `BOOTSTRAP_ADMIN_USERNAME` / `BOOTSTRAP_ADMIN_PASSWORD` 时创建，否则跳过。
- `INTENT_MOCK_MODE` 默认关闭（`false`）。

本地开发沿用 `application.yml` 的开发默认值，仅用于本地联调，不得带入生产。

## 端侧接入鉴权（Android）

除 `/api/v1/health`、`/api/v1/auth/register`、`/api/v1/auth/login` 外，其余接口都需要 `Authorization: Bearer <token>`。Android 接入方案：

1. 首次使用调用 `POST /api/v1/auth/register` 注册，或 `POST /api/v1/auth/login` 登录，从 `data.token` 取令牌（`tokenType=Bearer`，`expiresIn` 单位为秒）。
2. 令牌保存在本地安全存储（后续接入 Android Keystore；MVP 阶段可先用内存或偏好暂存）。
3. 所有云端请求由 `core:network` 的 HTTP 客户端统一注入 `Authorization` 头（OkHttp Interceptor）。
4. 收到 `401 UNAUTHORIZED` 时清除本地令牌并引导重新登录，网络层不自动重试 401。

该能力属于 `core:network`（成员 C）；后端契约已稳定在 `contracts/openapi/intent-api.yaml` 与 `contracts/examples/auth-response.json`。在端侧完成前，本地联调可先用开发环境内置账号 `admin/admin123`、`user/user123`（仅开发环境）或注册新账号。
