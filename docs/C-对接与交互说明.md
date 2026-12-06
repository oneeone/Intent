# C · 对接与交互说明

---

## 一、上游依赖（本侧调用的接口）

| 接口 | 提供方 | 使用场景 | 当前实现 | 切换真实实现后的改动 | 待补事项 |
| --- | --- | --- | --- | --- | --- |
| `RuleRepository.observeRules / save / delete` | B | 规则列表、新建、编辑、启停、删除 | `InMemoryRuleRepository` | 仅替换构造注入，签名不变 | Room 的 `RuleEntity` 缺 `timeWindow`、`exceptions` 两列，直接切换会丢字段 |
| `NotificationRepository.observeRecords / save / clear` | B | 收纳箱、详情、今日已处理 | `InMemoryNotificationRepository` | 同上，仅替换构造注入 | `save` 需保持「同 key 覆盖」语义，去重依赖该行为 |
| `RuleEngine.decide(envelope, rules)` | B | 生成 `DecisionResult` | 已实现 | 无 | `matches` 目前只判断包名、类别、关键词，未判断时间窗与例外；编辑页已保留这两项字段，暂未生效 |
| `RiskGuard.apply(envelope, candidate)` | B | 安全兜底，覆盖验证码、金融、低置信度 | 已实现 | 无 | 无 |
| `PlatformCapability.healthState / refreshHealth / setProtectionEnabled` | A | 首页状态卡、运行状态页、保护开关 | `FakePlatformCapability` | 仅替换实现，页面签名不变 | 需真实 `appState` 与权限探测结果 |
| `CloudGateway.compileRule(text)` | D | 新建规则「生成」 | `MockCloudGateway` | 仅替换实现 | 需正式错误码清单；当前直接展示 `code` 原文 |
| `CloudGateway.classify(envelope)` | D | 暂未接入主链路 | `MockCloudGateway` | 第二周接入 | 需一组「输入 envelope → 输出分类」样例，用于补充页面来源标记 |

**`HealthState` 的使用方式**（A 调整字段时需注意）

- 运行中判定：`appState == RUNNING || appState == DEGRADED`。`DANGER_PAUSED` 与 `UNCONFIGURED` 一律按「未运行」展示，返回这两态时请在 `limitations` 中给出可读原因，否则用户只能看到「已暂停」。
- 运行状态页固定展示六个布尔：`notificationAccessGranted`、`policyAccessGranted`、`notificationPostingGranted`、`listenerConnected`、`preSilenceAvailable`、`proxyAlertAvailable`，另加 `verificationLevel` 与 `limitations`。新增字段可同步展示，删除字段会直接导致页面空缺。
- 首页状态卡与运行状态页共用同一份 `healthState`，只需保证其为 `StateFlow` 并随系统状态推送。

---

## 二、下游接口（本侧提供的约定）

**面向 A**

- 设置项落盘键：`protection`、`night_quiet`（22:00–07:00）、`remember_time`（`HH:mm`）、`preference_tone`（`important`／`balanced`／`all`）。真实代理提醒可直接读取这几个键，无需额外封装。
- 运行状态页入口已就绪（设置 → 运行状态），提供真实 `healthState` 后页面自动反映；「重新检测」按钮调用 `refreshHealth()`。
- 代理提醒执行结果当前无展示位：需回传「已提醒／失败＋原因」后，在详情页增加一行状态，属第二周接口补充。

**面向 B**

- 规则表单提交字段：`name`、`keywords`、`categories`（七类多选）、`priority`（0–100 数字输入）、`action`（五选一）、`packageNames`（暂未开放入口）。时间窗与例外已保留字段，未提供编辑 UI。
- 纠错目前仅在本地记录 id（`corrected_ids`），未形成 `CorrectionEvent` 发送给 B；如需对接，请提供接收口。
- 「处理完成」不以删除记录表达：左滑操作为向 `completedAt` 写入 `通知键 → 时间戳`，列表按该映射过滤。统计「已处理」应读取该映射，而非判断记录是否仍存在。

**面向 D**

- 自然语言输入样例：「促销通知别烦我」「家人消息一定要提醒」「快递到了告诉我」。`compileRule` 返回的 `RuleDraft` 使用 `name / keywords / categories / action / priority`；`confidence` 不使用（页面已移除），`requiresConfirmation` 默认按 true 处理。
- 失败时仅展示 `CloudResult.Failure.code`，未做错误码到中文的映射。提供「错误码 → 用户可读提示」后即可接入。
- 分类结果（`classify`）第二周接入：接入后详情页增加一行「云端判断：类别／置信度」，本地裁决仍为最终结果。

---

## 三、依赖顺序

分工文档 7.2 的主链路，按本侧视角说明：

| 顺序 | 前置 | 本侧状态 |
| --- | --- | --- |
| 1 | A 冻结 `NotificationEnvelope` | 已按冻结字段接入，未改结构 |
| 2 | B 冻结 `DecisionResult` | 已接入，展示 `action / reasonCode / risk / confidence / matchedRuleId` |
| 3 | B 冻结 `Rule` → D 冻结 `RuleDraft` → 确认页 | 确认页已按 `Rule` 字段完成，D 替换真实返回无需改页面 |
| 4 | A 冻结 `HealthState` → 运行状态页 | 页面已按现有字段完成 |
| 5 | D 冻结 OpenAPI 与错误码 → 接入真实云端 | 当前为 Mock，错误码直接展示，等待清单 |

**结论**：上述五步均不阻塞本侧，使用 Fake／Mock 即可完整运行；对方切换真实实现时，仅需替换构造注入处。

---

## 四、已确定的约定（可直接沿用）

- **动作文案**：`PROTECT` 保护、`ALERT` 提醒、`SILENCE` 静默、`ARCHIVE` 收纳、`DEFER` 稍后。A 的提醒文案与 B 的日志建议统一，避免同一动作多种叫法。
- **列表默认优先级**：PROTECT 90、ALERT 70、SILENCE 40、ARCHIVE 40、DEFER 30，仅在规则未命中时用于列表排序，不是决策优先级，不作为业务权重。
- **「今日已处理」口径**：按自然日（本机时区）统计 `completedAt` 中当日时间戳，首页与我的页共用同一份数据，改口径只需改一处。
- **账号隔离**：身份为 `guest` 或手机号，数据键为 `store_<id>_records / _rules / _completed / _nickname / _avatar / _avatar_path`。多账号历史查询按该键规则实现。
- **编解码**：对外仅暴露 `LocalStore` 六个函数（`encodeRecords / decodeRecords / encodeRules / decodeRules / encodeCompleted / decodeCompleted`），纯函数、不访问存储，可直接用于单测。

---

## 五、变更通知

- 修改共享字段：先在群里说明，再改代码，同时更新本文件与 `core/model` 样例，不接受仅口头变更。
- 仅修改页面层（文案、布局、路由）时，在提交信息中列明涉及路由，并 @ 需要回归的人员。
- 新增可选字段不视为破坏性变更；删除字段或修改语义需四人确认，本侧删除字段的后果是页面直接空缺。
- 路由调整（如详情页由列表下标改为通知键）会同步在 PR 说明中列出，避免演示脚本失效。

---

## 六、待协调事项（按优先级）

1. **B**：为 `RuleEntity` 补 `timeWindow`、`exceptions`，并使 `RuleEngine.matches` 判断时间窗与例外，否则编辑页这两项始终不生效。
2. **A**：提供真实 `healthState`；若会出现 `DANGER_PAUSED`，请在 `limitations` 中写明原因。
3. **A**：提供代理提醒执行结果（成功／失败＋原因），用于详情页展示。
4. **D**：提供错误码清单（码 → 中文提示），以及 `classify` 的输入输出样例。

---

## 七、运行方式

```powershell
$env:JAVA_HOME='D:\Android\jdk17\jdk-17.0.21.1+2'
$env:GRADLE_USER_HOME='D:\Android\.gradle'
cd android
gradle -Dorg.gradle.java.installations.paths=$env:JAVA_HOME :app:assembleDebug

adb install -r app/build/outputs/apk/debug/app-debug.apk
gradle :app:connectedDebugAndroidTest   # 界面测试 4 条，需模拟器在线
```

演示路线：启动 → 收纳箱左滑一条 → 首页今日已处理 +1 → 规则页新建一条 → 我的页登录再退出，验证数据隔离。

---

## 八、已知限制

- 手机号登录仅为本地校验，未接入真实短信；任意 11 位号码加 4 位以上验证码即可登录。
- 「接入 AI」仅为版面占位，未接入模型；一句话建规则由本地 Mock 按关键词生成草稿。
- 记录、规则、健康状态、分类结果均为本地 Fake／Mock，落盘走 SharedPreferences，未接入真实监听、Room 与云端。
- 仅在 AOSP 模拟器 `Intent_API36` 验证，未上真机。
- 详情页以列表下标定位，列表变化时可能错位，后续改用通知键。
