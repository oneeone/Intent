# C · 对接与交互说明

> 这页写给 A / B / D 和后面接手的人：我依赖谁、谁依赖我、接口现在是什么状态、换真实实现时各自要动什么、什么变了要找谁。跑起来的命令放在最后。

---

## 一、我依赖谁（入向）

| 接口 | 谁提供 | 我用在哪 | 现在拿什么顶着 | 换成真实实现后我要动的地方 | 现在还缺什么 |
| --- | --- | --- | --- | --- | --- |
| `RuleRepository.observeRules / save / delete` | B | 规则列表、新建、编辑、启停、删除 | `InMemoryRuleRepository` | 不用改，构造处换成 Room 版即可 | Room 的 `RuleEntity` 没有 `timeWindow`、`exceptions` 两列，直接切会丢字段 |
| `NotificationRepository.observeRecords / save / clear` | B | 收纳箱、详情、今日已处理 | `InMemoryNotificationRepository` | 同上，只换构造 | 需要 `save` 保持「同 key 覆盖」，我依赖它做去重 |
| `RuleEngine.decide(envelope, rules)` | B | 生成 `DecisionResult` | 已实现 | 不用改 | `matches` 目前只看包名／类别／关键词，没判时间窗和例外，我在编辑页留了这两项但暂时不生效 |
| `RiskGuard.apply(envelope, candidate)` | B | 安全兜底，保护验证码／金融／低置信度 | 已实现 | 不用改 | 无 |
| `PlatformCapability.healthState / refreshHealth / setProtectionEnabled` | A | 首页状态卡、运行状态页、保护开关 | `FakePlatformCapability` | 只换实现，页面签名不变 | 需要真实的 `appState` 与权限探测结果 |
| `CloudGateway.compileRule(text)` | D | 新建规则「生成」 | `MockCloudGateway` | 只换实现 | 需要正式的错误码清单，我现在是直接把 `code` 原样展示给用户 |
| `CloudGateway.classify(envelope)` | D | 暂未进主链路 | `MockCloudGateway` | 第二周接 | 需要一组「输入 envelope → 输出分类」样例，方便我补页面上的来源标记 |

**我对 `HealthState` 的实际用法**（A 改字段时注意）

- 运行中判定：`appState == RUNNING || appState == DEGRADED`。**`DANGER_PAUSED` 和 `UNCONFIGURED` 我一律当「未运行」展示**，所以 A 返回这两态时，请同时在 `limitations` 里给一句人能看懂的原因，否则用户只看到「已暂停」不知道为什么。
- 运行状态页固定展示六个布尔：`notificationAccessGranted`、`policyAccessGranted`、`notificationPostingGranted`、`listenerConnected`、`preSilenceAvailable`、`proxyAlertAvailable`，再加 `verificationLevel` 与 `limitations`。新增字段我可以加显示，但删字段会直接导致页面空白。
- 首页状态卡与运行状态页共用同一份 `healthState`，A 只需保证它是 `StateFlow` 且会随系统状态变化推送。

---

## 二、谁依赖我（出向）

**给 A**

- 设置值落盘键：`protection`、`night_quiet`（22:00–07:00）、`remember_time`（`HH:mm`）、`preference_tone`（`important`／`balanced`／`all`）。A 要做真实代理提醒时可以直接读这几个键，不用我再包一层。
- 运行状态页入口已就绪（设置 → 运行状态），A 只要给真实 `healthState`，页面自动反映；「重新检测」按钮调用 `refreshHealth()`。
- 代理提醒的执行结果我这边没有位置展示：需要 A 回传「已提醒 / 失败 + 原因」后，我在详情页加一行状态，这属于第二周的接口补充。

**给 B**

- 规则表单提交的字段：`name`、`keywords`、`categories`（七类多选）、`priority`（0–100 数字输入）、`action`（五选一）、`packageNames`（暂未开放入口）。时间窗与例外我留了字段但没做编辑 UI。
- 纠错目前只在本地记 id（`corrected_ids`），没有形成 `CorrectionEvent` 发给 B；要接的话需要 B 给一个接收口。
- 我不会删记录来表达「处理完了」：左滑是往 `completedAt` 里写 `通知键 → 时间戳`，列表按这个过滤。B 那边统计「已处理」时应看这个映射，而不是看记录是否还在。

**给 D**

- 自然语言输入样例：「促销通知别烦我」「家人消息一定要提醒」「快递到了告诉我」。`compileRule` 返回的 `RuleDraft` 我直接用 `name / keywords / categories / action / priority`，`confidence` 我不用（页面上已删掉），`requiresConfirmation` 我默认按 true 处理。
- 失败时我只展示 `CloudResult.Failure.code`，没有做错误码到中文的映射。D 给一份「错误码 → 用户能看懂的一句话」我就接上。
- 分类结果（`classify`）第二周接：接上后详情页会多一行「云端判断：类别 / 置信度」，本地裁决仍然是最终结果。

---

## 三、先后顺序（谁卡谁）

分工文档 7.2 的主链路，按我的视角翻译一遍：

| 顺序 | 前置 | 我这边的状态 |
| --- | --- | --- |
| 1 | A 冻结 `NotificationEnvelope` | 已按冻结字段接，未改结构 |
| 2 | B 冻结 `DecisionResult` | 已接，展示 `action / reasonCode / risk / confidence / matchedRuleId` |
| 3 | B 冻结 `Rule` → D 冻结 `RuleDraft` → 我确认页 | 确认页已按 `Rule` 字段做完，D 换真实返回不用改页面 |
| 4 | A 冻结 `HealthState` → 我运行状态页 | 页面已按现有字段做完 |
| 5 | D 冻结 OpenAPI 与错误码 → 我接真实云端 | 现在是 Mock，错误码直接展示，等清单 |

**结论**：这五步我都不需要等别人，全部用 Fake / Mock 顶着能跑；别人换真实的，我只是替换构造函数那几行。

---

## 四、我这边定下来的约定（可以直接抄）

- **动作文案**：`PROTECT` 保护、`ALERT` 提醒、`SILENCE` 静默、`ARCHIVE` 收纳、`DEFER` 稍后。A 做提醒文案、B 做日志时建议统一，避免同一个动作三个叫法。
- **排序用的默认优先级**：PROTECT 90、ALERT 70、SILENCE 40、ARCHIVE 40、DEFER 30，仅在规则没命中时用于列表排序，**不是决策优先级**，别拿它当业务权重。
- **「今日已处理」口径**：按自然日（本机时区）统计 `completedAt` 里今天的时间戳，首页与我的页共用同一份数据，改口径只改一处。
- **账号隔离**：身份是 `guest` 或手机号，数据键为 `store_<id>_records / _rules / _completed / _nickname / _avatar / _avatar_path`。B 若要做多账号的历史查询，键规则按这个来。
- **编解码**：对外只有 `LocalStore` 的六个函数（`encodeRecords / decodeRecords / encodeRules / decodeRules / encodeCompleted / decodeCompleted`），纯函数、不碰存储，谁要写单测可以直接调。

---

## 五、变更怎么通知

- 改共享字段：**先在群里说，再改代码，同时更新本文件和 `core/model` 样例**，不接受只在聊天里口头改。
- 我只改页面层时（文案、布局、路由），在提交信息里写清动了哪些路由，@ 需要回归的人。
- 新增可选字段不算破坏；删字段或改语义必须四人确认——我这边删字段的后果是页面直接空白。
- 我的路由如果改了（比如详情页从下标换成通知键），会同时在 PR 说明里列出来，避免演示脚本失效。

---

## 六、当前请求（按优先级）

1. **B**：给 `RuleEntity` 补 `timeWindow`、`exceptions`，并让 `RuleEngine.matches` 判断时间窗与例外——否则我编辑页留的这两项永远是装饰。
2. **A**：给真实 `healthState`；若会出现 `DANGER_PAUSED`，请在 `limitations` 写明原因。
3. **A**：代理提醒的执行结果（成功／失败＋原因），我在详情页加展示。
4. **D**：错误码清单（码 → 中文提示），以及 `classify` 的输入输出样例。

---

## 七、跑起来

```powershell
$env:JAVA_HOME='D:\Android\jdk17\jdk-17.0.21.1+2'
$env:GRADLE_USER_HOME='D:\Android\.gradle'
cd android
gradle -Dorg.gradle.java.installations.paths=$env:JAVA_HOME :app:assembleDebug

adb install -r app/build/outputs/apk/debug/app-debug.apk
gradle :app:connectedDebugAndroidTest   # 界面测试 4 条，需模拟器在线
```

演示路线：启动 → 收纳箱左滑一条 → 首页今日已处理 +1 → 规则页新建一条 → 我的页登录再退出，看数据隔离。

---

## 八、已知限制

- 手机号登录只是本地校验，没接真实短信；任意 11 位 + 4 位验证码即可登录。
- 「接入 AI」只是版面，没接模型；一句话建规则由本地 Mock 按关键词生成草稿。
- 记录、规则、健康状态、分类结果全部是本地 Fake / Mock，落盘走 SharedPreferences，没接真实监听、Room 与云端。
- 只在 AOSP 模拟器 `Intent_API36` 验证，未上真机。
- 详情页用列表下标定位，列表变化时可能错位，后续改用通知键。
