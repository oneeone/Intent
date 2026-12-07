# NotificationEnvelope 对接契约

本文档是成员 A（通知接入与仿真）和成员 B（规则引擎与数据）之间的共享约定。公共 Kotlin 字段和 JSON Schema 不因本文档新增字段；如需修改字段，必须先在 PR 中说明并由 A、B 共同评审。

## 当前验证边界

- 当前阶段：`FAKE_ONLY`。
- A 可以提供 Fake 通知和 Android `NotificationListenerService` 的映射代码。
- 没有真机证据时，不宣称厂商 ROM、后台保活、真实跳转或系统勿扰策略已经验证。
- `NotificationEnvelope` 不得引入 `Notification`、`StatusBarNotification`、`Context`、`PendingIntent` 等 Android 类型。

## 字段语义

| 字段 | 生产方 | B/下游消费约定 |
|---|---|---|
| `eventId` | A 的通知适配器或 Fake 测试器 | 一次通知事件的唯一标识；用于 `DecisionResult.eventId` 和日志关联。Fake 测试器在同一实例内按序号生成稳定 ID。 |
| `notificationKey` | A 的适配器 | 通知来源的稳定键，用于收纳箱去重；同一通知重复投递或更新时必须保持不变，不得包含当前时间或随机数。真实通知优先使用 `android|StatusBarNotification.key`，系统 Key 缺失时使用 `android|包名|userId|通知ID|tag`；Fake 场景使用 `fake|场景|序号`。 |
| `packageName` | A | 非空 Android 包名；规则可按包名匹配。 |
| `channelId` | A | 来源没有通知渠道时为 `null`，不可用空字符串假装有渠道。 |
| `postedAtEpochMillis` | A | Unix Epoch 毫秒，非负；不使用秒，也不使用本地格式化字符串。 |
| `title` | A | 最多 120 字符，允许为空；来源没有标题时使用空字符串。B 不应把空标题当作关键词命中。 |
| `content` | A | 最多 1000 字符，允许为空；来源没有正文时使用空字符串。B 不应把空正文当作关键词命中。标题和正文同时为空时，安全层返回 `FIELDS_MISSING_PROTECTED` 并强制 `PROTECT`。 |
| `categoryHint` | A | 可选的来源侧分类提示，不是最终决策；省略、未知或无法判断时默认为 `UNKNOWN`。B 可以将其作为规则匹配条件。 |
| `sensitiveSignals` | A | 可选字段；省略时默认为空集合。仅使用固定枚举标签，不在该字段存放验证码、金额、手机号等原文。 |
| `hasOpenAction` | A | 是否存在可尝试的打开动作；为 `false` 不代表通知一定不可查看。 |

JSON 长度、枚举和必填约束以 [`contracts/schemas/notification-envelope.schema.json`](../contracts/schemas/notification-envelope.schema.json) 为准。

## Fake 场景基线

| 场景 | `categoryHint` | `sensitiveSignals` | 特殊字段约定 |
|---|---|---|---|
| OTP | `OTP` | `OTP` | 内容使用 `[OTP]` 占位符，不放真实验证码。 |
| 金融 | `FINANCE` | `AMOUNT`, `BANK_CARD` | 内容使用 `[AMOUNT]` 占位符，不放真实金额或卡号。 |
| 物流 | `LOGISTICS` | `ORDER_ID` | 用于验证包裹类规则和去重。 |
| 真人消息 | `HUMAN_MESSAGE` | 空集合 | 用于验证真人消息保护规则。 |
| 促销 | `PROMOTION` | 空集合 | 用于验证静默、归档等低风险规则。 |
| 字段缺失 | `UNKNOWN` | 空集合 | `title`、`content` 为空，`channelId` 为 `null`；规则应回退到安全默认行为。 |

## A 与 B 的交接检查清单

- B 的规则引擎只读取领域字段，不依赖 Android 对象。
- B 的去重使用 `notificationKey`；决策关联使用 `eventId`。
- 规则匹配必须能处理空标题、空正文和 `null channelId`，不能因字段缺失崩溃。
- 标题与正文同时为空时，匹配逻辑不得放行，安全层必须返回 `FIELDS_MISSING_PROTECTED` 并强制 `PROTECT`。
- A 修改字段含义或 Fake 场景时，必须同步更新本文件、Schema 和测试。
- B 修改 `Rule`、`RuleDraft` 或决策结果时，必须保持 `NotificationEnvelope` 字段不变，或在同一 PR 中明确提出契约变更。
