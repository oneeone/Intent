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

本地开发必须显式启用 `dev` profile：JWT 密钥与 `admin/admin123`、`user/user123` 演示账号只存在于 `application-dev.yml`，不会进入基础配置。

```bash
# macOS / Linux
SPRING_PROFILES_ACTIVE=dev ./mvnw spring-boot:run
```

```powershell
# Windows PowerShell
$env:SPRING_PROFILES_ACTIVE="dev"; .\mvnw.cmd spring-boot:run
```

默认端口为 `8080`。基础 `application.yml` 不提供任何 JWT 密钥或内置账号；未启用 `dev`/`test`/`prod` 时会直接启动失败（fail closed），避免误用公开占位密钥或演示账号。所有响应都包含 `X-Request-Id`，日志不得记录真实通知正文。

## 生产环境配置

生产环境通过 `SPRING_PROFILES_ACTIVE=prod` 激活 `application-prod.yml`，安全要求与本地开发不同：

- `JWT_SECRET` 必须显式提供，长度至少 256 位（32 字节），且不得使用历史公开占位密钥；漏配或配置非法时应用启动失败。
- 内置账号不提供默认值；仅在显式设置 `BOOTSTRAP_ADMIN_USERNAME` / `BOOTSTRAP_ADMIN_PASSWORD`（或 `BOOTSTRAP_DEMO_*`）时创建，否则跳过。用户名和密码必须成对提供；生产环境拒绝 `admin123`、`user123` 等演示密码，且密码长度至少 12 位。
- `INTENT_MOCK_MODE` 默认关闭（`false`）。
- `Dockerfile` 默认设置 `SPRING_PROFILES_ACTIVE=prod`，容器启动时必须注入上述环境变量，未注入会按 fail closed 处理。

## 端侧接入鉴权（Android）

除 `/api/v1/health`、`/api/v1/auth/register`、`/api/v1/auth/login` 外，其余接口都需要 `Authorization: Bearer <token>`。

当前端侧状态：`android/core/network` 已提供 `AuthTokenStore` 与 `AuthorizedCloudTransport`（统一注入 Bearer 头、过期令牌不注入、401 清除会话，并有单元测试覆盖），但尚未接入真实 HTTP 客户端；`CloudGateway` 仍只有 `MockCloudGateway`，`MainViewModel` 也未向服务端发起真实 HTTP 请求，因此本次服务端开启鉴权**不会破坏现有端侧调用**。端侧登录目前是本地账号隔离（手机号 + 验证码），尚未接入服务端 `auth` 接口。

接入真实云端调用时，按以下方案完成（属于 `core:network` 的后续任务）：

1. 调用 `POST /api/v1/auth/register` 或 `POST /api/v1/auth/login`，从 `data.token` 取令牌（`tokenType=Bearer`，`expiresIn` 单位为秒），按 `expiresIn` 换算出 `AuthSession.expiresAtMillis` 并记录 `username`/`role` 与服务端账号的映射。
2. 用 `AuthTokenStore` 保存会话；生产实现使用 Android Keystore / EncryptedSharedPreferences，令牌只保存在端侧，不写入日志或导出包。
3. 将真实 HTTP 客户端包装为 `AuthorizedCloudTransport`，由它统一注入 `Authorization: Bearer <token>`；调用方不应自行拼接鉴权头。
4. 收到 `401 UNAUTHORIZED` 时会话会被清除，上层应引导重新登录，网络层不自动重试 401；收到 `403 FORBIDDEN` 时提示无权限，不改用本地降级绕过。
5. 服务端不提供“免鉴权业务旁路”。端侧完成登录与注入前，本地联调可先启用 `dev` profile 并使用 `admin/admin123`、`user/user123`（仅开发环境），或注册新账号。

契约以 `contracts/openapi/intent-api.yaml` 与 `contracts/examples/auth-response.json` 为准。

## 测试

测试通过 `@ActiveProfiles("test")` 使用 `src/test/resources/application-test.yml`（H2 内存库、固定测试密钥与测试账号），不依赖本地 PostgreSQL。

```bash
./mvnw verify
```

## 模型网关（ModelGateway）

规则编译与通知分类不再直接写死判定逻辑，而是统一通过 `ModelGateway`（`com.oneeone.intent.gateway`）调用模型。业务层只依赖该端口，具体模型供应商隔离在基础设施层，支持可替换实现：

- `MockModelGateway`：首个接入的模型，确定性返回固定结构输出，无需任何密钥，供客户端联调与降级。
- `UnavailableModelGateway`：真实模型未接入时使用，所有调用统一返回 `SERVICE_UNAVAILABLE`。
- `CircuitBreakerModelGateway`：外层熔断装饰器，连续失败达到阈值后进入熔断，冷却期内直接返回 `SERVICE_UNAVAILABLE`。

每次模型输出都会先经过 `ModelOutputValidator` 做 JSON 解析、必填字段、类型、长度、范围与枚举白名单校验（与 `contracts/schemas/rule-draft.schema.json` 及 OpenAPI 约束一致），非法结果映射为 `MODEL_OUTPUT_INVALID`。响应 `data` 中额外携带 `modelProfile`（模型/提示/Schema 版本）用于问题复现。

模型切换由 `intent.mock-mode` 控制：`true` 使用 Mock 模型，`false` 使用不可用实现（真实模型为后续任务）。熔断阈值与冷却时间通过 `intent.model.circuit-breaker-*` 配置。健康检查 `GET /api/v1/health` 会反映模型可用性：模型不可用时 `status` 返回 `DEGRADED`。

## 接入真实模型前的门槛

- 输入先完成脱敏和长度限制。
- 模型输出经过 JSON Schema、枚举和风险校验。
- 超时、非法输出和低置信度返回安全建议。
- Android 仍通过本地 `RiskGuard` 决定最终动作。

### 模型请求预算

规则编译和通知分类各有一个进程内令牌桶。每个桶默认容量 10，每秒补充 2 个令牌。容量至少为 1，补充速率必须为正。HTTP 429 返回 RATE_LIMITED 和 Retry-After（等待秒数，向上取整）。同一接口的用户共享额度。

单次模型等待预算由 `intent.model.timeout-ms` 控制（环境变量 `INTENT_MODEL_TIMEOUT_MS`，默认 1500 毫秒）。超时会请求中断，接入真实模型时还需配置网络超时。缓存默认保留 60 秒，最多 256 项，满时先清理过期项，再淘汰最久未访问的结果。

[D-W3-01 模型评测结果与复测方法](MODEL_EVALUATION.md)

第三周本机演示、版本与回归步骤见 [LOCAL_DEMO.md](LOCAL_DEMO.md)。
