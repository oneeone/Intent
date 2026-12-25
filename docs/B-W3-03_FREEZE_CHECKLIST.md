# B-W3-03 本地核心冻结清单（草稿）

> 状态：**草稿，待最终联调与全员复核，不是正式冻结记录**（更新于 2026-12-25；`main = ed980e8e20f5bcb4715da8b8f30d7a1064f9c9db`）。B 侧三个核心 PR 已于 2026-12-22 11:20–11:21（+08）实际合入：`#46` → `38088aa1`、`#67` → `5b15fba0`、`#75` → `6d59da55`；本地核心的云端建议边界、确认门、跨午夜「窗口开始日」、规则/快照同一 Room 事务、schema v1–v4 资产与迁移测试已进入 `main`。C 侧 `#73` 于 2026-12-22 22:06（+08）合入：merge `1ad77483`（规则解释、演示数据恢复及演示 UI），不改变 B 本地核心语义。B 的接线 `#80` 于 2026-12-24 22:46（+08）实际合入：merge `ed980e8e20f5bcb4715da8b8f30d7a1064f9c9db`，应用层确认门、保存结果驱动页面状态、失败保留与模拟调用路径已在 main。下文按实际合入版本回填。
>
> **仍待完成的是 `#79` 监听整合及最后一处失败补偿**：`#79` 当前候选为 **`6da6dff8aec4f6319cf6d23caf46f8abaa99edea`**，已同步含 `#80` 的当前 main `ed980e8`，**包含 #80 的最终页面保存态、保存失败重试、防重复提交以及相关应用层测试改动**；分支 clean，但尚未合入主线，`#78` 继续保留「草稿」。B 已于 2026-12-25 对该 head 做正式复审，结论仍 **CHANGES_REQUESTED**（[B 评审 6498542953](https://github.com/oneeone/Intent/pull/79#pullrequestreview-6498542953)）；此前 `6b959155` 的阻塞多数已修，剩余阻塞是跨自然日后前一天失败/缺失的摘要不会继续补偿，详见 §9。
>
> 新候选的已修项：`RuleCreateScreen/MainViewModel/MainActivity` 已含 #80 最终保存态；每日摘要有账号摘要值+自然日稳定键、`setAndAllowWhileIdle` 闹钟与进程内到点 timer、真实条数/应用数文案以及同一天失败后的重试；`NotificationEventBus.publishPosted` 已在 mapper 前过滤 `FLAG_GROUP_SUMMARY` 并补模拟器 summary/child 用例；ingress 经 `CloudSuggestionRouter.ingress → CloudSuggestionDecision`，`AppDecisionWiringTest` 共15条及新增脚本化网关测试覆盖关闭云端、异常/失败码回退、取消释键、恢复后同键去重和新键正常；CI run `51612614627`/`51612614638`/`51612614751` success。B 实际下载制品对账：notification `commit.txt=6da6dff…`、`apk-sha256=69b4abeed7cc002aec9c44d5310358bec77e1f69467049ac7676fc8136f06911`，closure 9条 + draft-save 1条 + batch 1条（count=20、elapsedMs=1271）+ restart 3条，合计14条；migration XML 3/3。它是 CI 模拟器/单测证据，不是 B 本机重跑或真机。剩余阻塞与复现见 B 新评审及 §9；仍不把 Mock/FAKE_ONLY 或进程内 timer 写成真实 HTTP/灭进程系统闹钟已验收。
>
> B 的接线 PR `#80` 已实际合入：head `9301ded154b54f25bf7fc6157498a79376b43e73`，merge **`ed980e8e20f5bcb4715da8b8f30d7a1064f9c9db`**（2026-12-24 22:46 +08）。它包含 `f00fb4ff` 的完整页面保存态：保存中禁用提交/丢弃、成功清草稿前不提前跳完成页、拒绝/仓储失败保留草稿并显示可重试错误；C 已正式批准 `9301ded`，D 已复核确认通过，merge 后 main CI run `51607839465` 的 `verify`、`data-migration-emulator` success。`#80` 自身只接 main 的 Mock `simulateIncoming`；B 另提 PR `#84`（head `a3ca769`）补 `NETWORK_UNREACHABLE` 用户文案，基于 `ed980e8`，CI run `51609230380` 两项 success，待 C/D/A 复核、未合入；`#79 6da6dff` 的 APK 未包含 #84 改动，它不声称真实 HTTP 已接入。A/C/D 对整合版的复核、跨日失败补偿、汇总与端到端设备证据补齐前，不去掉「草稿」。

## 1. 范围

本地核心 = 纯 JVM 决策三件套 + 数据层：

| 模块 | 冻结内容 |
| --- | --- |
| `:core:model` | `NotificationEnvelope`、`Rule`、`RuleDraft`、`DecisionResult`、`RuleSnapshot`、`CloudSuggestion`（IF-01/02/03/04/08 的 Kotlin 映射） |
| `:core:rule` | `RuleEngine`：条件匹配、冲突排序、时间窗与例外 |
| `:core:safety` | `RiskGuard`：五类保护及其覆盖顺序 |
| `:core:decision` | `LocalDecisionService`（RuleEngine→RiskGuard 编排）、`CloudSuggestionDecision`（云端建议边界）、`RuleDraftAssembler`（确认门）、`CloudClassificationOutcome`（失败码收口） |
| `:core:data` | Room v4（`rules` / `notifications` / `rule_snapshots`）、`IntentMigrations`、Repository 接口与 Room/InMemory 两套实现、`SnapshottingRuleRepository` 事务 |

不在本地核心范围：`:core:notification`、`:core:system`（A），`:feature:*` 客户端（C），`server/`（D）。

## 2. 契约版本（IF-02/03/04/06/08）

| 接口 | 名称 | 状态 | 样例 / 文档 |
| --- | --- | --- | --- |
| IF-02 | Rule | 已冻结；`days` 按「窗口开始日」**自 `#67` 合入生效**（merge `5b15fba0`） | `contracts/schemas/rule.schema.json`（`main ed980e8` 为「窗口开始日」，见 §3.2；`#79 6da6dff` 已同步当前 main，但仍未合入） |
| IF-03 | DecisionResult | 已冻结 | `contracts/examples/decision-result.json`、`contracts/schemas/reason-codes.md` |
| IF-04 | RuleDraft | 已冻结 | `contracts/schemas/rule-draft.schema.json` |
| IF-06 | Repository | 已冻结；事务/schema/迁移资产**自 `#75` 合入生效**（merge `6d59da55`）；监听入口查重口径仍待 `#79` 合入 | `contracts/schemas/repository.md`（`#77` 已回填 #75 生效版本并注明 `#79` 最新 head 与阻塞，见其最新评审记录；监听入口口径仍标注待合入） |
| IF-08 | CorrectionEvent | 已冻结 | `contracts/schemas/correction-event.schema.json` |

**生效版本标注（2026-12-22 按实际 merge commit 回填）**

| 条款 | 引入 PR / head | 实际合入版本 | 当前状态与说明 |
| --- | --- | --- | --- |
| IF-02「窗口开始日」 | `#67` / `5626f42` | merge `5b15fba0` 已入 `main` | **已生效**：`main` 上 `days=[FRIDAY]`、22:00–07:00 覆盖至周六 06:59，07:00 起不命中；`#79 6da6dff` 已同步当前 main 基线但未合入，不替代主线生效版本 |
| IF-06 规则与快照同一 Room 事务 | `#75` / `c9a2de9` | merge `6d59da55` 已入 `main` | **已生效**：`main` 的 `AccountStores.open` 传 `database.withTransaction`；内存仓储/单测保持默认直接执行 |
| IF-06 schema v1–v4 资产、迁移测试与迁移 CI | `#75` / `c9a2de9` | merge `6d59da55` 已入 `main` | **已生效**：`main` 已包含 `schemas/.../{1,2,3,4}.json`、`IntentDatabaseMigrationTest` 与 `data-migration-emulator` 任务 |
| B-W2-03 云端建议边界与确认门 | `#46` / `a85487b` | 核心库 merge `38088aa1`、应用接线 merge `ed980e8` 均已入 `main` | **核心库与应用 Mock 接线已生效**：`#80` `9301ded` 的保存顺序、成功落库后提交、页面保存中/错误态与重入守卫已随 merge `ed980e8` 进 main，最终候选 main run `51607839465` 两项 success；`#79 6da6dff` 已同步并包含 #80 改动，但整个整合 PR 未合入且 B 仍 CHANGES_REQUESTED（跨日摘要补偿），真实入口端到端未通过。`#84 a3ca769` 仅补 NETWORK_UNREACHABLE 文案、CI两项success、未合入且不在 #79 APK；验证仍 Mock，不等于真实 HTTP 完成。 |
| IF-06 监听入口同键查重、保留首条记录、裁决与执行结果 | `#79` / `6da6dff` | **未合入** | 当前 `main ed980e8` 仍没有 `:core:processing` 与执行结果存储；只有通用仓储 `save` 的同键整条覆盖。`#79 6da6dff` 已同步 main、clean，接入路由并保留先查重，页面保存态/账号键摘要/定时调度/失败补偿/分组过滤已大幅补齐；B 最新 review `6498542953` 仍 CHANGES_REQUESTED，剩余跨自然日的失败/缺失摘要补偿缺口。 |

## 3. 决策语义

### 3.1 规则匹配与冲突
- 只考虑 `enabled = true` 的规则；每条规则依次过「例外 → 时间窗 → 普通条件」，例外命中即整条跳过；
- 普通条件：包名、类别、关键词中**已设置**的条件同时满足（AND），三者全空视为不匹配；
- 冲突排序固定为 `priority` 降序 → `version` 降序 → `id` 升序，取第一条；
- 没有启用规则命中：`DEFAULT_POLICY` + `PROTECT` + `NO_RULE_PROTECTED`。

### 3.2 时间窗
- 区间左闭右开 `[startMinute, endMinute)`；`endMinute < startMinute` 表示跨午夜，命中条件 `nowMinute >= startMinute || nowMinute < endMinute`；
- `days` 为空表示每天；
- **（自 `#67` 合入生效，merge commit `5b15fba0`）** `days` 表示**窗口开始日**：跨午夜窗口的后半天（`nowMinute < endMinute`）按前一天的星期判定，`days=[FRIDAY]` 的 22:00–07:00 覆盖周五 22:00 至周六 06:59，周六 07:00 起不命中。`main ed980e8` 的 `RuleEngine`、`RuleEngineTest` 与 `rule.schema.json` 已同步；`#79 6da6dff` 已同步当前 main，未合入，生效版本仍只记主线 `#67`；
- 不跨午夜的窗口按触发当天判定。

### 3.3 原因码
- `LOCAL_RULE`：`LOCAL_RULE_MATCHED` / `LOCAL_RULE_TIME_WINDOW` / `LOCAL_RULE_WITH_EXCEPTIONS`（时间窗与例外同时存在时归 `TIME_WINDOW`）；
- `DEFAULT_POLICY`：`NO_RULE_PROTECTED`；
- `SAFETY_POLICY`（`RiskGuard` 判定顺序）：`FIELDS_MISSING_PROTECTED`（标题正文都空）→ `OTP_PROTECTED`（`categoryHint == OTP` 或信号含 OTP）→ `FINANCE_PROTECTED`（`categoryHint == FINANCE` 或信号含 BANK_CARD / AMOUNT）→ `LOW_CONFIDENCE_PROTECTED`（LOW 且动作不是 PROTECT）→ `HIGH_RISK_PROTECTED`（风险 ≥ HIGH 且动作不是 PROTECT）；覆盖时保留 `matchedRuleId`，用时钟重打 `decidedAtEpochMillis`；
- `CLOUD_SUGGESTION` 白名单六个：`OTP_PROTECTED`、`FINANCE_PROTECTED`、`HUMAN_MESSAGE`、`LOGISTICS`、`PROMOTION`、`UNKNOWN_PROTECTED`（旧 `FINANCE` 不再产生）。

### 3.4 云端建议边界（`#46`，核心库自 merge `38088aa1` 起已在 `main`）
- 入口：`CloudSuggestionDecision.decide(envelope, rules, suggestion, cloudLatencyMillis)` 与 `decide(envelope, rules, outcome: CloudClassificationOutcome)`；
- 本地命中规则（`LOCAL_RULE`）时直接返回本地结论，云端建议不覆盖；
- `suggestion = null` 或 `outcome = Failed(code)`（五个失败码 `MODEL_TIMEOUT`、`RATE_LIMITED`、`SERVICE_UNAVAILABLE`、`MODEL_OUTPUT_INVALID`、`NETWORK_UNREACHABLE` 以及未知码）→ 走本地结论，`latencyMillis` 保持本地值；
- 无本地规则且云端有建议：候选 `source = CLOUD_SUGGESTION`、`latencyMillis = cloudLatencyMillis`；过 `RiskGuard` 前把云端 category 里的 OTP/FINANCE 并进通知副本（任一端 OTP 即 OTP，其次 FINANCE），`envelope` 本身不改；
- 云端的低置信度、高风险建议同样受 `RiskGuard` 约束。

### 3.5 规则草稿确认门（`#46`，核心库自 merge `38088aa1` 起已在 `main`）
- `RuleDraftAssembler.assemble(draft, id, version = 1, enabled = true, confirmedByUser: Boolean)`，`confirmedByUser` 无默认值、必须显式传入；
- 只有 `draft.requiresConfirmation && confirmedByUser` 都为 true 才组装；`id`、`version` 本地生成；确认后的规则可被下一条通知命中（`RuleDraftConfirmationFlowTest` 6 条）；
- **应用层接线边界**：`#80`（head `9301ded`，C/D已复核通过）已实际合入，merge `ed980e8`。它让 `MainViewModel.saveDraft` 在确认回调调用组装器，并新增 `ConfirmedDraftCommitter`：规则仓储成功后才能在 `onCommitted` 新增自定义项、清理草稿归属和草稿；确认被拒或仓储失败不新增规则/自定义项、保留草稿并显示错误。`f00fb4ff` 起页面也已等待 `draft == null && !saving` 才进完成页，保存中禁用重复提交/丢弃，失败展示 `draftSaveError`，ViewModel 重入直接返回并 `finally` 解锁。`#80` 还把原 main 的 `simulateIncoming` 经 `CloudSuggestionRouter` 接入 `CloudSuggestionDecision`。真实通知 ingress 在 `#79 6da6dff` 已接入 `CloudSuggestionRouter.ingress → CloudSuggestionRouter.decide → CloudSuggestionDecision`，且候选包含 #80 的最终页面态、拒绝后重试、防重复提交及测试；它尚未合入且 B 对 6da6 仍 CHANGES_REQUESTED（摘要跨日失败补偿），未完成前 B-W2-03 不报完全闭环。

## 4. 数据层

- 数据库版本 4。`rules`（PK `id`，索引 `priority`、`enabled`）、`notifications`（PK `notificationKey`，索引 `decidedAtEpochMillis`、`eventId`、`matchedRuleId`）、`rule_snapshots`（PK `(ruleId, version)`，索引 `savedAtEpochMillis`）；
- 迁移链 `MIGRATION_1_2` → `MIGRATION_2_3` → `MIGRATION_3_4`：v1 九列 rules → v2 加时间窗/例外七列（默认 NULL / ''）→ v3 加 `notifications` 表与 rules 两索引 → v4 加 `rule_snapshots` 表，升级前的规则不补历史快照；
- schema 资产：`android/core/data/schemas/com.oneeone.intent.data.IntentDatabase/{1,2,3,4}.json`（identityHash 见 `docs/B-W3-02_migration_perf.md`）；**已随 `#75` 合入 `main`（merge `6d59da55`）**，当前 main `ed980e8` 继续包含；`#79 6da6dff` 已同步当前 main，候选也包含四版资产，但整支未合入；
- 统一入口 `buildIntentDatabase(context, name = "intent.db", allowDestructiveFallback = false)`，始终挂 `IntentMigrations.ALL`；
- 写规则（**同一 Room 事务自 `#75` 合入生效，merge `6d59da55`**）：`SnapshottingRuleRepository.save(rule)` 在 `inTransaction` 里执行 `delegate.save(rule)` 与 `snapshots.record(RuleSnapshot(rule, now()))`；`main` 的 Room 装配（`AccountStores.open`）传 `database.withTransaction`，两次写任一失败整体回滚；内存仓储与单测走默认直接执行。`#79 6da6dff` 已同步当前 main，包含该主线装配与迁移资产；其 CI `data-migration-emulator` 3/3 success，但整支尚未合入，不能替代主线生效 `#75`。
- 快照读：`observeHistory(ruleId)` 按 `version DESC, savedAt DESC`；`getSnapshot(ruleId, version)`；`latestSnapshot(ruleId)` 取版本最大；`latestSnapshotBefore(ruleId, before)` 取 `savedAt <= before` 且 `savedAt DESC, version DESC` 第一条；`record` 覆盖 `(ruleId, version)`；
- **通知写入分两层（不要混写）**：
  - **通用仓储层（已有能力，并非 `#75` 新增，也不依赖 `#79`）**：`NotificationRepository.save(record)` 自仓储初版起就按 `notificationKey` 主键整条 upsert/覆盖（Room 为 `OnConflictStrategy.REPLACE`，InMemory 先过滤同键再追加），同键再次 `save` 会连 `eventId`、正文与裁决一起替换；它**不判断首条**，也不保存代理提醒执行结果。`containsNotification(notificationKey)` 只回答当前账号仓储中该键是否已存在。`#75` 新增的是规则/快照事务、schema 资产与迁移测试，不是该覆盖能力。
  - **监听主链路（`#79` 引入，未合入；最新复核 head `6da6dff`，B CHANGES_REQUESTED）**：`NotificationIngressProcessor` 在裁决和保存前，用内存中的在途/近期键 + **当前账号仓储**的 `containsNotification(notificationKey)` 查重。同键重投直接返回 `Duplicate`，不重新裁决、不 `save`、不重复执行代理提醒，因此保留**首条记录、首条裁决与首份执行结果**；后次投递的 `eventId` 与正文不生效。进程重启或处理器重建后靠 DB `containsNotification` 拒绝已落库的键；运行期清空或过期删除记录时同时清近期键缓存。同键只更新正文不覆盖首条，行为待单独定义；
  - **执行结果（`#79` 引入，未合入）**：`DecisionExecutionStore` 在 app 侧按「账号 + `notificationKey`」写 SharedPreferences；展示和恢复时校验记录的 `eventId`，清空和过期时同步清理。规则、通知与执行结果都按当前账号隔离。新增的每日汇总是另一条写入路径，它不经过 `NotificationIngressProcessor`，其账号键、调度、执行文案与剩余跨日补偿缺口见本清单 §9；
- 已知边界：`rule_snapshots` 只有 `savedAtEpochMillis` 单列索引，`(ruleId, savedAtEpochMillis)` 复合索引未加；不做分页；快照只按规则维度查。

## 5. 演示数据

- `MainViewModel.seedRules` 3 条：
  - `seed-family` 家人消息必达：`HUMAN_MESSAGE`，`PROTECT`，priority 90；
  - `seed-logistics` 物流进度提醒：`LOGISTICS`，`ALERT`，priority 60；
  - `seed-promotion` 促销通知安静收纳：`PROMOTION`，keywords `优惠`/`促销`，`ARCHIVE`，priority 40。
- `FakeNotificationSource.samples(now)` 默认只返回 **3 条**：包裹状态更新（LOGISTICS，`postedAt=now`）、限时优惠（PROMOTION，`now-1_000`）、新消息（HUMAN_MESSAGE，`now-2_000`）；不包含 OTP、FINANCE、空字段。需要六类场景时应使用 `FakeNotificationSource.create(scenario, sequence, now)` 逐条生成，或用 `FakeNotificationTester.sendAll()` 默认遍历 `FakeNotificationScenario.entries` 的 OTP、FINANCE、LOGISTICS、HUMAN_MESSAGE、PROMOTION、MISSING_FIELDS 六类。`FakeNotificationSourceTest.legacy samples remain stable for the existing fake inbox` 锁定默认 samples 仍为上述三条；
- 「恢复演示数据」（C-W3-02，`#73` 已合入当前 main：merge `1ad77483`，2026-12-22 22:06 +08；包含 #74 与回滚修复；属 C 侧功能，不在一/二节本地核心冻结范围内）：同一 Room 事务内清空并重建当前账号的规则、通知，事务成功后更新完成态、纠错与偏好；不动账号与登录状态。

## 6. 性能基线

2026-12-19 本机 JVM（Windows、JDK 17、`--offline`）实测，`RuleDecisionPerformanceTest`：200 条规则、预热 200 次、采样 500 次，单次 `LocalDecisionService.decide(envelope, rules)`：

| 场景 | avg | p50 | p95 | p99 | 吞吐 |
| --- | --- | --- | --- | --- | --- |
| 命中（200 条中 10 条匹配） | 26.7 µs | 18.6 µs | 27.7 µs | 61.3 µs | 37,393 次/秒 |
| 不命中（默认保护） | 9.8 µs | 9.6 µs | 11.0 µs | 11.8 µs | 101,889 次/秒 |

只含本地裁决（`RuleEngine` + `RiskGuard`），不含网络、云端与 Room；演示报告里本地裁决 P95 与包含网络的端云耗时分列（`#75` 里 D 的意见）。

## 7. 验证基线

- 合入前在 PR head 上的本地/CI 证据：`#46` 的 `:core:decision:test` 34 条通过；`#67` 的 `:core:rule:test` 26 条、`:core:decision:test` 19 条通过；`#75` 的 `verify` 与 `data-migration-emulator` 通过。它们记录的是各自 PR head 的结果；
- **B 核心合入 `main` 的验证**：`#46/#67/#75` 合入后 main `6d59da55`（随后到 `1ad77483`）的 Android CI run `50962274032` 的 `verify`、`data-migration-emulator` 均 success。`verify` 已执行 `:core:model:test :core:rule:test :core:safety:test :core:decision:test testDebugUnitTest lintDebug assembleDebug`；迁移制品 `data-migration-emulator-results` 中 `IntentDatabaseMigrationTest` 三条全部 PASSED（`tests=3 failures=0 errors=0 skipped=0`，`:migrateFrom1To4KeepsLegacyRuleAndFillsDefaults`、`:migrateFrom2To4KeepsTimeWindowAndExceptions`、`:migrateFrom3To4KeepsNotificationsAndStartsEmptySnapshotHistory`）。D 已核对三组实际 merge SHA 与主线历史一致；
- 应用层接线与最终候选验证：`#80` head `9301ded154b54f25bf7fc6157498a79376b43e73` **已于 2026-12-24 22:46（+08）合入 main，merge `ed980e8e20f5bcb4715da8b8f30d7a1064f9c9db`**。`saveDraft` 走 `RuleDraftAssembler`，仅在规则保存成功后才追加同 ID 自定义项、清 pending 与草稿；拒绝/写库失败不提交并保留草稿、显示错误。`f00fb4ff` 起页面保存态已完整修复：点击只置 `saveRequested`，`draft == null && !saving` 才进完成页，保存中禁用提交/丢弃并显示「正在保存…」，失败展示 `draftSaveError` 且可重试，ViewModel 有 `_savingDraft/_draftSaveError`、重入返回及 `finally` 解锁。PR head CI run `51078535808` 与 merge 后 main run `51607839465` 的两项均 success；C 正式批准 `9301ded`，D 复核确认通过。B 另开 `#84`（head `a3ca769`，基 `ed980e8`）仅补 `NETWORK_UNREACHABLE` 文案与单测，CI run `51609230380` 的 verify、data-migration-emulator success，待复核未合入、不在 #79 APK 内。`#79` 当前候选 `6da6dff` 的 Android CI run `51612614627`、examples `51612614638`、Windows verify `51612614751` 均 success；B 实际下载制品对账：notification `commit.txt=6da6dff…`、APK SHA-256 `69b4abeed7cc002aec9c44d5310358bec77e1f69467049ac7676fc8136f06911`、closure 9 + draft-save 1 + batch 1（20条，本次1271ms）+ restart 3 = 14条模拟器测试，migration XML 3/3；这些只证明该候选的 CI 用例，不包含 B 本机重跑、真实 HTTP、灭进程后系统闹钟唤醒或真机。
- 真机与厂商 ROM 行为不在本地核心验证范围，仍标 `DEVICE_REQUIRED`。

## 8. 变更规则

- 冻结后共享语义（匹配、排序、时间窗、原因码、RiskGuard 顺序、云端建议边界、确认门、数据库结构）不再口头修改；需要改动时必须同步改 schema/样例、契约文档与测试，并同步 C、D；
- 冻结后仅接受 P0/P1 缺陷修复。

## 9. 待回填

- 生效基线：当前 `main = ed980e8e20f5bcb4715da8b8f30d7a1064f9c9db`（2026-12-25 核对）；B 的 `#46/#67/#75` 与 C 的 `#73` 已在其中，B 的 `#80` 已实际合入为 `ed980e8`，merge 后 main CI run `51607839465` verify、data-migration-emulator success。`#79` 最新候选 `6da6dff8aec4f6319cf6d23caf46f8abaa99edea` 已同步该 main（含 #80 改动）、clean但尚未合入；B 最新评审 CHANGES_REQUESTED（6498542953），不能回填 #79 的 merge SHA；
- IF-02「窗口开始日」生效版本：**已回填** `#67` 的 merge commit `5b15fba0`（main 已生效并沿用到 `ed980e8`；`#79 6da6dff` 已同步当前 main 基线，未合入）；
- IF-06 同一 Room 事务、schema 资产、迁移测试生效版本：**已回填** `#75` 的 merge commit `6d59da55`（main CI `50962274032` verify + migration-emulator success，迁移 3/3）；
- B-W2-03 核心交付基线：**已回填** `#46` 的 merge commit `38088aa1`（核心库 `CloudSuggestionDecision` / `RuleDraftAssembler` / `CloudClassificationOutcome` 已进 main）；应用层接线 `#80` head `9301ded154b54f25bf7fc6157498a79376b43e73` 已实际合入，**merge `ed980e8e20f5bcb4715da8b8f30d7a1064f9c9db`**，含 `f00fb4ff` 的完整页面保存态；PR CI run `51078535808` 与 merge 后 main CI run `51607839465` 均两项 success。C、D 复核通过，A 已完成最终合并。B-W2-03 的真实通知端到端仍随 `#79` 验收，不把 App Mock 合入写成端到端完成；`#84` 是另开的文案小修，head `a3ca769`、CI run `51609230380` 两项 success，未合入；
- IF-06 监听入口查重与执行结果口径生效版本：仍待回填 `#79`（或最终替代提交）的 merge commit SHA；当前 `#79 6da6dff` 整体未合入，已同步当前 main 并包含 #80 改动，B 最新评审为 CHANGES_REQUESTED（[6498542953](https://github.com/oneeone/Intent/pull/79#pullrequestreview-6498542953)）。候选已过滤 group summary、补账号键/定时/失败补偿及脚本化网关测试，但仍有跨自然日的失败/缺失摘要不补偿阻塞；不写已生效。
- 每日汇总（`#79 6da6dff` 新增于候选，未合入/未验收）：`DailyDigestBuilder.key` 用 SHA-256(accountId) 前16字节hex + 本地自然日构造稳定键与 eventId，明文账号不进入键，旧无账号前缀的 DAILY_DIGEST 记录作为升级兼容按账号库内认领；`DailyDigestReceiver` 用 `setAndAllowWhileIdle` 同步非精确闹钟，ViewModel 进程存活时另有到点 timer；`DecisionActionExecutor` 经 `DigestSummary` 只向通知输出条数/应用数与日期标题；`DailyDigestDelivery` 对已有匹配 eventId 的 PUBLISHED 结果不重发，对仍被枚举到的失败/缺失结果重试。CI 已核：通知相关14条（含分组摘要过滤、草稿失败/连点、同进程到点摘要、进程重启恢复已有摘要 missing execution等）及 JVM `DailyDigestBuilderTest`（账号/日期键、相邻日、暂停/失败重试、legacy migrate）通过。**B 阻塞**：`maybeCreateDailyDigest` 在 D 日结果 FAILED/UNSUPPORTED/SKIPPED 或缺失后仍把 `digest_due_date` 推进为 D+1；D+1 日到点枚举只含 D+1，不再重试 D，故跨自然日的失败/缺失无法补偿。详见 B review 6498542953。修复并重新验证前不写成完整失败补偿；OS 闹钟实际唤醒灭进程与真实设备触发也无证据，不能拿同进程 timer 测试代替。
- 端云联调结果（B-W2-03）：核心库单测与 `#80` 应用层 JVM 测试已验证 Mock 建议、失败码、异常回退、本地规则优先、确认门及保存成功/失败顺序，验证等级 **FAKE_ONLY / Mock**。D 在 #82 `95526fb` 报告用 `#80` Kotlin 逻辑与临时 HTTP 适配器接到 local-demo Jar，验证拒绝、写库失败后修改重试、本地优先、503/429 与停服保护；这是本机 HTTP + JVM，正式 Android 网络装配未替换，真实模型未加载。`#79 6da6dff` 已把真实入口经 `CloudSuggestionRouter.ingress → decide/classify → CloudSuggestionDecision` 接线，关闭云端不调用、异常/失败码回退本地、取消继续抛出释键、恢复后同键去重和新键正常已有脚本化网关单测（候选 `AppDecisionWiringTest` 共15条通过 CI）；应用内仍固定 `MockCloudGateway`，未验证真实 HTTP/手机断网/真实模型/厂商ROM，验证等级仍 Mock/FAKE_ONLY，不能写成真实端到端通过。
- 正式冻结条件：以上合入提交经实际 diff/CI 核对并回填、`#80` 与 `#79` 的保存流程在最新合并候选上复核、每日汇总阻塞修复、端到端结果补齐、A/C/D 复核通过后，才能去掉文首「草稿」并声明本地核心冻结；
- 复合索引（可选）：若 C 要求则排 v5 迁移（`MIGRATION_4_5` + `5.json` + 迁移测试）。
