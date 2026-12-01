# 三周开发责任边界

| 成员 | 主责板块 | 当前底座入口 | 主要对接 |
|---|---|---|---|
| 成员 A | Android 系统接入与仿真 | `core:notification`、`core:system`、`feature:health` | B 的领域契约、C 的状态页面 |
| 成员 B | 本地规则引擎与数据 | `core:model`、`core:rule`、`core:safety`、`core:data` | A 的通知对象、C 的仓储接口、D 的规则草案 |
| 成员 C | Android 产品界面与流程 | `app`、`feature:rules`、`feature:inbox`、`feature:health`、`feature:onboarding` | A 的健康状态、B 的 Repository、D 的 Mock API |
| 成员 D | 后端、AI 与端云契约 | `server`、`contracts`、`core:network` | B 的 RuleDraft、C 的调用流程 |

## 对接顺序

1. 先冻结共享对象和样例，再开发实现。
2. 系统能力未完成时，C 使用 `FakePlatformCapability`；后端未完成时使用本地 Mock。
3. 任何接口变更先改 `contracts`，再同步 Android 和后端。
4. 阻塞任务当天在协作表登记，不通过私聊隐藏依赖。

## 代码评审责任

- A 评审 Android 系统 API、权限和厂商能力边界。
- B 评审规则语义、风险保护和持久化一致性。
- C 评审页面状态、错误恢复和用户操作闭环。
- D 评审 OpenAPI、Schema、错误码、脱敏和云端降级。
