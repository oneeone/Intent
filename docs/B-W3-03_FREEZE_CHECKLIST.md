# B-W3-03 本地核心冻结清单（草稿）

> 状态：**草稿，待最终联调与全员复核，不是正式冻结记录**（更新于 2026-12-23；`main = 1ad77483`）。B 侧三个 PR 已于 2026-12-22 11:20–11:21（+08）实际合入：`#46` → `38088aa1`、`#67` → `5b15fba0`、`#75` → `6d59da55`；本地核心的云端建议边界、确认门、跨午夜「窗口开始日」、规则/快照同一 Room 事务、schema v1–v4 资产与迁移测试已进入 `main`。C 侧 `#73` 也已于 2026-12-22 22:06（+08）合入当前 main：merge `1ad77483`（规则解释、演示数据恢复及演示 UI），不改变 B 本地核心语义。下文按实际合入版本回填。
>
> **仍待完成的是 `#79` 监听整合、应用接线合入与最终联调证据**：`#79` 仍停在 head `66ce69b`（2026-12-22 08:00 +08），只同步了当时的 main，不含后续 #46/#67/#75/#73；它尚未修复 C 指出的系统分组汇总通知落库问题，对当前 main `1ad77483` 已冲突。B 已于 2026-12-22 11:14 对 `66ce69b` 的 B 侧范围重新 APPROVED，但 `#79` 整体未合入。B 的接线 PR `#80` 已按 A/D 复核意见更新到 **`9301ded154b54f25bf7fc6157498a79376b43e73`**：`saveDraft` 走 `RuleDraftAssembler`，且仅在规则保存成功后新增自定义项、清理草稿归属；失败保留草稿并显示错误。D 已复核 `9301ded` 通过，CI run `51078535808` 的 `verify`、`data-migration-emulator` success；C 的批准在旧提交 `5abdf154`，`9301ded` 仍待 A 复核，尚未合入。`#80` 只接当前 main 的 Mock `simulateIncoming`，不含 `#79` 的真实通知入口；最终整合版仍需把 `#79` 的 ingress 接入同一路由并重跑模拟器，A/C/D 对正式冻结版的复核与端到端证据补齐前，不去掉「草稿」。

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
| IF-02 | Rule | 已冻结；`days` 按「窗口开始日」**自 `#67` 合入生效**（merge `5b15fba0`） | `contracts/schemas/rule.schema.json`（`main` 已改为「窗口开始日」，见 §3.2；`#79 66ce69b` 尚未同步新 main，分支代码仍是旧语义） |
| IF-03 | DecisionResult | 已冻结 | `contracts/examples/decision-result.json`、`contracts/schemas/reason-codes.md` |
| IF-04 | RuleDraft | 已冻结 | `contracts/schemas/rule-draft.schema.json` |
| IF-06 | Repository | 已冻结；事务/schema/迁移资产**自 `#75` 合入生效**（merge `6d59da55`）；监听入口查重口径仍待 `#79` 合入 | `contracts/schemas/repository.md`（`#77` 已回填 #75 生效版本，head `75354995`；`#79` 的监听入口口径仍标注待合入） |
| IF-08 | CorrectionEvent | 已冻结 | `contracts/schemas/correction-event.schema.json` |

**生效版本标注（2026-12-22 按实际 merge commit 回填）**

| 条款 | 引入 PR / head | 实际合入版本 | 当前状态与说明 |
| --- | --- | --- | --- |
| IF-02「窗口开始日」 | `#67` / `5626f42` | merge `5b15fba0` 已入 `main` | **已生效**：`main` 上 `days=[FRIDAY]`、22:00–07:00 覆盖至周六 06:59，07:00 起不命中；`#79 66ce69b` 尚未同步新 main，仍为旧分支代码 |
| IF-06 规则与快照同一 Room 事务 | `#75` / `c9a2de9` | merge `6d59da55` 已入 `main` | **已生效**：`main` 的 `AccountStores.open` 传 `database.withTransaction`；内存仓储/单测保持默认直接执行 |
| IF-06 schema v1–v4 资产、迁移测试与迁移 CI | `#75` / `c9a2de9` | merge `6d59da55` 已入 `main` | **已生效**：`main` 已包含 `schemas/.../{1,2,3,4}.json`、`IntentDatabaseMigrationTest` 与 `data-migration-emulator` 任务 |
| B-W2-03 云端建议边界与确认门 | `#46` / `a85487b` | merge `38088aa1` 已入 `main` | **核心库已生效**；应用接线候选 `#80` 最新 `9301ded`，已补保存顺序、失败保留与错误态，D 复核通过、CI success，待 A 复核/合入；端到端证据仍待补齐，见 §3.4/§3.5/§9 |
| IF-06 监听入口同键查重、保留首条记录、裁决与执行结果 | `#79` / `66ce69b` | **未合入** | 当前 `main 1ad77483` 仍没有 `:core:processing` 与执行结果存储；只有通用仓储 `save` 的同键整条覆盖。`#79` 的 B 侧已复核旧 head，C 指出的汇总通知阻塞未关闭 |

## 3. 决策语义

### 3.1 规则匹配与冲突
- 只考虑 `enabled = true` 的规则；每条规则依次过「例外 → 时间窗 → 普通条件」，例外命中即整条跳过；
- 普通条件：包名、类别、关键词中**已设置**的条件同时满足（AND），三者全空视为不匹配；
- 冲突排序固定为 `priority` 降序 → `version` 降序 → `id` 升序，取第一条；
- 没有启用规则命中：`DEFAULT_POLICY` + `PROTECT` + `NO_RULE_PROTECTED`。

### 3.2 时间窗
- 区间左闭右开 `[startMinute, endMinute)`；`endMinute < startMinute` 表示跨午夜，命中条件 `nowMinute >= startMinute || nowMinute < endMinute`；
- `days` 为空表示每天；
- **（自 `#67` 合入生效，merge commit `5b15fba0`）** `days` 表示**窗口开始日**：跨午夜窗口的后半天（`nowMinute < endMinute`）按前一天的星期判定，`days=[FRIDAY]` 的 22:00–07:00 覆盖周五 22:00 至周六 06:59，周六 07:00 起不命中。`main` 的 `RuleEngine`、`RuleEngineTest` 与 `rule.schema.json` 已同步；`#79 66ce69b` 尚未同步新 main，不在其分支上提前宣称生效；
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
- **应用层接线边界**：`#80`（最新 head `9301ded`，待 A 复核合入）已让 `MainViewModel.saveDraft` 在确认回调调用组装器，并新增 `ConfirmedDraftCommitter`：规则仓储成功后才能在 `onCommitted` 新增自定义项、清理草稿归属和草稿；确认被拒或仓储失败不新增规则/自定义项、保留草稿并显示错误。`#80` 还把当前 main 的 `simulateIncoming` 经 `CloudSuggestionRouter` 接入 `CloudSuggestionDecision`；它尚未合入，真实通知 ingress 在 `#79`，未完成前 B-W2-03 不报完全闭环。

## 4. 数据层

- 数据库版本 4。`rules`（PK `id`，索引 `priority`、`enabled`）、`notifications`（PK `notificationKey`，索引 `decidedAtEpochMillis`、`eventId`、`matchedRuleId`）、`rule_snapshots`（PK `(ruleId, version)`，索引 `savedAtEpochMillis`）；
- 迁移链 `MIGRATION_1_2` → `MIGRATION_2_3` → `MIGRATION_3_4`：v1 九列 rules → v2 加时间窗/例外七列（默认 NULL / ''）→ v3 加 `notifications` 表与 rules 两索引 → v4 加 `rule_snapshots` 表，升级前的规则不补历史快照；
- schema 资产：`android/core/data/schemas/com.oneeone.intent.data.IntentDatabase/{1,2,3,4}.json`（identityHash 见 `docs/B-W3-02_migration_perf.md`）；**已随 `#75` 合入 `main`（merge `6d59da55`）**；`#79 66ce69b` 尚未同步新 main，分支上仍没有这些文件；
- 统一入口 `buildIntentDatabase(context, name = "intent.db", allowDestructiveFallback = false)`，始终挂 `IntentMigrations.ALL`；
- 写规则（**同一 Room 事务自 `#75` 合入生效，merge `6d59da55`**）：`SnapshottingRuleRepository.save(rule)` 在 `inTransaction` 里执行 `delegate.save(rule)` 与 `snapshots.record(RuleSnapshot(rule, now()))`；`main` 的 Room 装配（`AccountStores.open`）传 `database.withTransaction`，两次写任一失败整体回滚；内存仓储与单测走默认直接执行。`#79 66ce69b` 尚未同步新 main，不在其分支上提前宣称已包含；同步后以新 head 实测为准；
- 快照读：`observeHistory(ruleId)` 按 `version DESC, savedAt DESC`；`getSnapshot(ruleId, version)`；`latestSnapshot(ruleId)` 取版本最大；`latestSnapshotBefore(ruleId, before)` 取 `savedAt <= before` 且 `savedAt DESC, version DESC` 第一条；`record` 覆盖 `(ruleId, version)`；
- **通知写入分两层（不要混写）**：
  - **通用仓储层（`main 6d59da55` 已有，不依赖 `#79`）**：`NotificationRepository.save(record)` 按 `notificationKey` 主键整条 upsert/覆盖（Room 为 `OnConflictStrategy.REPLACE`，InMemory 先过滤同键再追加），同键再次 `save` 会连 `eventId`、正文与裁决一起替换；它**不判断首条**，也不保存代理提醒执行结果。`containsNotification(notificationKey)` 只回答当前账号仓储中该键是否已存在；
  - **监听主链路（`#79` 引入，未合入；最新复核 head `66ce69b`）**：`NotificationIngressProcessor` 在裁决和保存前，用内存中的在途/近期键 + **当前账号仓储**的 `containsNotification(notificationKey)` 查重。同键重投直接返回 `Duplicate`，不重新裁决、不 `save`、不重复执行代理提醒，因此保留**首条记录、首条裁决与首份执行结果**；后次投递的 `eventId` 与正文不生效。进程重启或处理器重建后靠 DB `containsNotification` 拒绝已落库的键；运行期清空或过期删除记录时同时清近期键缓存。同键只更新正文不覆盖首条，行为待单独定义；
  - **执行结果（`#79` 引入，未合入）**：`DecisionExecutionStore` 在 app 侧按「账号 + `notificationKey`」写 SharedPreferences；展示和恢复时校验记录的 `eventId`，清空和过期时同步清理。规则、通知与执行结果都按当前账号隔离；
- 已知边界：`rule_snapshots` 只有 `savedAtEpochMillis` 单列索引，`(ruleId, savedAtEpochMillis)` 复合索引未加；不做分页；快照只按规则维度查。

## 5. 演示数据

- `MainViewModel.seedRules` 3 条：
  - `seed-family` 家人消息必达：`HUMAN_MESSAGE`，`PROTECT`，priority 90；
  - `seed-logistics` 物流进度提醒：`LOGISTICS`，`ALERT`，priority 60；
  - `seed-promotion` 促销通知安静收纳：`PROMOTION`，keywords `优惠`/`促销`，`ARCHIVE`，priority 40。
- `FakeNotificationSource.samples(now)` 6 条：登录安全验证（OTP）、账户交易提醒（FINANCE）、包裹状态更新（LOGISTICS）、新消息（HUMAN_MESSAGE）、限时优惠（PROMOTION）、空标题空正文（UNKNOWN）；`postedAt` 取入参 `now`，演示时用固定值；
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
- **合入后 B 核心所在的 `main`（`6d59da55`，随后当前 main 到 `1ad77483` 仅再合入 C 的 #73）的验证**：Android CI run `50962274032` 的 `verify`、`data-migration-emulator` 均 success。`verify` 已执行 `:core:model:test :core:rule:test :core:safety:test :core:decision:test testDebugUnitTest lintDebug assembleDebug`；迁移制品 `data-migration-emulator-results` 中 `IntentDatabaseMigrationTest` 三条全部 PASSED（`tests=3 failures=0 errors=0 skipped=0`，`:migrateFrom1To4KeepsLegacyRuleAndFillsDefaults`、`:migrateFrom2To4KeepsTimeWindowAndExceptions`、`:migrateFrom3To4KeepsNotificationsAndStartsEmptySnapshotHistory`）。这是 `main` 合入后真实跑出的结果；D 已核对 #46/#67/#75 三组实际 merge SHA 与主分支历史一致；
- 应用层接线（B-W2-03 后续）：PR `#80` 最新 head `9301ded154b54f25bf7fc6157498a79376b43e73`。`saveDraft` 走 `RuleDraftAssembler`，并改为规则保存成功后才追加同 ID 自定义项、清理草稿；拒绝/写库失败不提交并保留草稿、显示错误。当前 main 的 `simulateIncoming` 经 `CloudSuggestionRouter` 接 `CloudSuggestionDecision`；关闭云 AI 不调用网关，`Failure(code)` 保留原码、未知异常/无响应回退 `NETWORK_UNREACHABLE`，取消继续抛出。新增保存顺序/拒绝/仓储失败三条后 `AppDecisionWiringTest` 共 11 条；Android CI run `51078535808`（`verify`、`data-migration-emulator`）success。D 已于 2026-12-23 复核 `9301ded` 通过，并在临时 JVM HTTP 适配器联调中报告 78 项通过及拒绝/写库失败后修改重试、本地规则优先、503/429/停服保护；该证据是本机 HTTP + JVM、H2、Mock/`FAKE_ONLY`，未替换正式网络实现，也不含 `#79` 的真实通知 ingress或真机验收；
- 真机与厂商 ROM 行为不在本地核心验证范围，仍标 `DEVICE_REQUIRED`。

## 8. 变更规则

- 冻结后共享语义（匹配、排序、时间窗、原因码、RiskGuard 顺序、云端建议边界、确认门、数据库结构）不再口头修改；需要改动时必须同步改 schema/样例、契约文档与测试，并同步 C、D；
- 冻结后仅接受 P0/P1 缺陷修复。

## 9. 待回填

- 生效基线：当前 `main = 1ad77483`（2026-12-23 核对）；B 的 `#46/#67/#75` 已在其中，C 的 `#73` 已 merge `1ad77483`（2026-12-22 22:06 +08，仅 C 侧解释/演示与恢复数据）。`#79` 最新复核 head `66ce69b` 只同步旧 main，尚未合入且与当前 main 冲突；
- IF-02「窗口开始日」生效版本：**已回填** `#67` 的 merge commit `5b15fba0`（main 已生效；`#79 66ce69b` 同步新 main 前仍带旧语义）；
- IF-06 同一 Room 事务、schema 资产、迁移测试生效版本：**已回填** `#75` 的 merge commit `6d59da55`（main CI `50962274032` verify + migration-emulator success，迁移 3/3）；
- B-W2-03 核心交付基线：**已回填** `#46` 的 merge commit `38088aa1`（核心库 `CloudSuggestionDecision` / `RuleDraftAssembler` / `CloudClassificationOutcome` 已进 main）；应用层接线 PR `#80` 最新 head `9301ded154b54f25bf7fc6157498a79376b43e73`，基 main `1ad77483`，CI run `51078535808` 两项 success，D 复核通过；尚未合入，待 A 复核后回填实际 merge commit；
- IF-06 监听入口查重与执行结果口径生效版本：仍待回填 `#79`（或最终替代提交）的 merge commit SHA；当前 `#79` 整体未合入，系统分组汇总通知阻塞未关闭；
- 端云联调结果（B-W2-03）：核心库单测与 `#80` 应用层 JVM 测试已验证 Mock 建议、失败码、异常回退、本地规则优先、确认门及保存成功/失败顺序，验证等级 **FAKE_ONLY / Mock**。D 在 #82 `95526fb` 报告用 #80 `9301ded` 的 Kotlin 逻辑与临时 HTTP 适配器接到 local-demo Jar，验证拒绝、写库失败后修改重试、本地优先、503/429 与停服保护；这是本机 HTTP + JVM，正式 Android 网络装配未替换，真实模型未加载。最终整合版仍需把 `#79` 的监听裁决入口接到 `CloudSuggestionRouter`（或等价 suspend 适配），在包含 A 通知主链与 B/C/D 改动的同一候选版本重跑模拟器并补证据；真实模型/真机与系统监听整合仍未验证；
- 正式冻结条件：以上合入提交经实际 diff/CI 核对并回填、端到端结果补齐、A/C/D 复核通过后，才能去掉文首「草稿」并声明本地核心冻结；
- 复合索引（可选）：若 C 要求则排 v5 迁移（`MIGRATION_4_5` + `5.json` + 迁移测试）。
