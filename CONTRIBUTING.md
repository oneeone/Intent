# 协作约定

## 分支与提交

- 从 `main` 创建短生命周期分支，命名建议为 `feat/A-W1-01-notification-envelope`。
- 一次提交只解决一个明确问题，提交信息使用 `feat:`、`fix:`、`test:`、`docs:`、`refactor:` 或 `chore:` 前缀。
- 不直接向 `main` 推送功能代码；通过 Pull Request 合并。
- Pull Request 必须填写关联任务 ID、验收证据、风险和 Mock/真机状态。

## 契约变更

修改以下对象前，必须先更新 `contracts` 下的 Schema、OpenAPI 或样例，并在 Pull Request 中说明受影响模块：

- `NotificationEnvelope`
- `Rule` 与 `RuleDraft`
- `DecisionResult`
- `HealthState`
- API 错误码和响应格式

禁止在 Android 与后端各自维护同名但语义不同的字段。

## 安全规则

- 不提交真实通知正文、验证码、手机号、地址或金融数据。
- 不提交 API Key、签名文件和服务账号。
- 云端响应必须经过本地 Schema 校验与 `RiskGuard`，不能直接执行设备动作。
- 没有真机证据时，功能状态标记为 `FAKE_ONLY` 或 `UNVERIFIED`。

## 合并门槛

- 相关单元测试通过。
- Android 或后端对应构建通过。
- P0 行为具备可重复的 Mock 验收路径。
- 新增失败路径时，明确安全降级结果。
- 跨模块接口至少由一名使用方评审。
