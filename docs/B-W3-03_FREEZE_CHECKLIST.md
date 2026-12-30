# B-W3-03 本地核心冻结清单（最终回填稿）

> **状态：最终回填稿，仍为草稿，待 A/C/D 对最终文档快照复核后转正式冻结。** 更新于 2026-12-31；实际生效主线 `main = c7ede18c054087d45ff740c5b93f69b3b8be9b80`（2026-12-31 00:30 +08 合并 #79）。
>
> **实际生效版本**
>
> - 本地核心：`#46` → `38088aa12f6a7f2f5391eac1fb48b9d98ad15bf5`；`#67` → `5b15fba018fd6d27d4c144afe2aee9e472c40ec8`；`#75` → `6d59da55cb3dfd242c6ffff67b5003d4dc87796d`。
> - 应用接线与通知主链路：`#80` → `ed980e8e20f5bcb4715da8b8f30d7a1064f9c9db`；`#84` → `14793479191d510ee8556a0350106db85e124233`；`#79` → `c7ede18c054087d45ff740c5b93f69b3b8be9b80`。
> - 契约收尾：`#77` → `a1d8092b1db4210ff2cff03ae5a3fd607f4ab6e0`（仅文档）。
> - C 侧规则解释、演示初始化与恢复：`#73` → `1ad77483be9b4342f098d08980d1234a334988ce`，不改变本地核心语义。
> - 同期服务端依赖链 `#36/#44/#52/#76/#81/#82/#24` 已进入 main，最终回填前主线为 `f8c14c617f6b6c78660d0aa417e61fa76d3285a4`；它们不改变 B 本地决策契约。

## 1. 范围

本地核心 = 纯 JVM 决策三件套 + 数据层。

| 模块 | 冻结内容 |
| --- | --- |
| `:core:model` | `NotificationEnvelope`、`Rule`、`RuleDraft`、`DecisionResult`、`RuleSnapshot`、`CloudSuggestion` |
| `:core:rule` | `RuleEngine`：条件匹配、冲突排序、时间窗与例外 |
| `:core:safety` | `RiskGuard`：高风险、验证码、金融、字段缺失与低置信度保护 |
| `:core:decision` | `LocalDecisionService`、`CloudSuggestionDecision`、`RuleDraftAssembler`、`CloudClassificationOutcome` |
| `:core:data` | Room v4、schema v1–v4、`IntentMigrations`、Repository 接口及 Room/InMemory 实现、`SnapshottingRuleRepository` 事务 |
| `:core:processing`（经 #79 接入） | `NotificationIngressProcessor`：按当前账号仓储与在途键先查重、保留首条；新通知经脚本化云端网关回退本地裁决 |

不在本地核心冻结范围：`:core:notification`、`:core:system`（A）；`:feature:*`（C）；`server/`（D）；#86 可选 HTTP 网关与 #87 测试稳定性修正是独立 Draft，不改变本清单语义。

## 2. 契约版本（IF-02/03/04/06/08）

| 接口 | 名称 | 状态 | 生效版本 / 说明 |
| --- | --- | --- | --- |
| IF-02 | Rule | 已冻结、已生效 | `days` 按窗口开始日；自 `#67` merge `5b15fba0` 生效，沿用到 `c7ede18` |
| IF-03 | DecisionResult | 已冻结 | 白名单见 `contracts/schemas/reason-codes.md` |
| IF-04 | RuleDraft | 已冻结 | 确认前只是草案，确认门见 §3.5 |
| IF-06 | Repository | 已冻结、已生效 | 规则/快照同一 Room 事务、schema/迁移自 `#75`；监听去重保留首条、执行结果关联自 `#79`；文档由 `#77` 回填，后随 #79 生效 |
| IF-08 | CorrectionEvent | 已冻结 | `contracts/schemas/correction-event.schema.json` |

**实际生效版本对照**

| 条款 | 来源 | 实际合入版本 | 当前状态 |
| --- | --- | --- | --- |
| 云端建议不越权、确认门、原因码白名单 | `#46` | `38088aa1` | 核心库已生效；应用接线随 `#80` |
| 时间窗跨午夜 `days` 按开始日 | `#67` | `5b15fba0` | 已生效，沿用到 `c7ede18` |
| 规则与快照同一 Room 事务、v1–v4 schema/迁移测试 | `#75` | `6d59da55` | 已生效，沿用到 `c7ede18` |
| 应用层建议路由、确认保存顺序、失败保留与重试 | `#80` | `ed980e8` | 已生效，沿用到 `c7ede18` |
| `NETWORK_UNREACHABLE` 用户文案 | `#84` | `14793479` | 已生效，并保留于 `#79` |
| 通知 ingress 先查重保留首条、执行结果持久化、分组摘要过滤、每日摘要跨日补偿 | `#79` | `c7ede18c` | **已生效**；B/C/D 对 `79d4a35` 全票批准，合并后 CI 通过 |
| 监听入口与事务措辞文档 | `#77` | `a1d8092` | 已合入 main；第 52 行“InMemory 线性扫描”措辞属非阻塞文档后续 |

## 3. 决策语义

### 3.1 规则匹配与冲突

- 只考虑 `enabled = true` 的规则；每条规则依次过「例外 → 时间窗 → 普通条件」，例外命中即跳过整条规则。
- 普通条件：包名、类别、关键词中已设置的条件同时满足；三者全空不匹配。
- 冲突排序固定为 `priority` 降序 → `version` 降序 → `id` 升序，取第一条。
- 无启用规则命中：`DEFAULT_POLICY + PROTECT + NO_RULE_PROTECTED`。

### 3.2 时间窗

- 区间左闭右开 `[startMinute, endMinute)`；`endMinute < startMinute` 表示跨午夜。
- `days` 为空表示每天；非空时自 `#67` 起按窗口开始日判定：跨午夜后半天归前一天，`days=[FRIDAY]` 的 22:00–07:00 覆盖周五 22:00 至周六 06:59。

### 3.3 原因码

- `LOCAL_RULE`：`LOCAL_RULE_MATCHED` / `LOCAL_RULE_TIME_WINDOW` / `LOCAL_RULE_WITH_EXCEPTIONS`。
- `DEFAULT_POLICY`：`NO_RULE_PROTECTED`。
- `SAFETY_POLICY` 顺序：`FIELDS_MISSING_PROTECTED` → `OTP_PROTECTED` → `FINANCE_PROTECTED` → `LOW_CONFIDENCE_PROTECTED` → `HIGH_RISK_PROTECTED`。
- `CLOUD_SUGGESTION` 白名单六个：`OTP_PROTECTED`、`FINANCE_PROTECTED`、`HUMAN_MESSAGE`、`LOGISTICS`、`PROMOTION`、`UNKNOWN_PROTECTED`。

### 3.4 云端建议边界

- 本地规则命中时直接返回本地结论，云端不覆盖；关闭云端不调用网关。
- `MODEL_TIMEOUT`、`RATE_LIMITED`、`SERVICE_UNAVAILABLE`、`MODEL_OUTPUT_INVALID`、`NETWORK_UNREACHABLE` 或未知失败均回落本地，通知主链路默认保护；`NETWORK_UNREACHABLE` 用户文案为“连不上云端，检查网络后重试”。
- 仅无本地规则且云端成功时采纳建议并记录云端耗时；同样经过 `RiskGuard`，高风险/低置信度/受保护类别不能借建议越权。
- 真实 HTTP、端侧 `Retry-After` 自动策略、正式 Android 接线与真实模型不在本地核心冻结结论内；#86 适配器保持 Draft，D 的 JVM 回环结果仅记 FAKE_ONLY。

### 3.5 规则草稿确认门

- `RuleDraftAssembler.assemble` 要求 `requiresConfirmation && confirmedByUser`，确认后由本地生成 `id/version`。
- `#80` 起保存中禁用重复提交/丢弃；拒绝或仓储失败保留草稿、显示错误，不提前新增自定义项或清归属；仅规则落库成功后才提交自定义项、清草稿并进入完成态。

## 4. 数据层与通知主链路

- Room v4：`rules`、`notifications`、`rule_snapshots`；迁移链 `1→2→3→4`，升级前规则不补历史快照。
- `#75` 起 `SnapshottingRuleRepository.save` 与快照记录运行在同一 Room 事务，失败整体回滚。
- **通用 `save` 是已有能力**：按 `notificationKey` 整条 upsert/覆盖，不判断首条，不存执行结果；不是 `#75` 新增。
- **监听主链路自 `#79` merge `c7ede18c` 生效**：`NotificationIngressProcessor` 以在途/近期键和当前账号仓储的 `containsNotification(notificationKey)` 查重。同键重投直接 `Duplicate`，不重新裁决、不覆盖首条、不重复提醒；SQL 用主键/标识查询，InMemory 为线性扫描。后续来源更换 ID/tag 导致键变化时按新通知处理。
- `DecisionExecutionStore` 按账号与 `notificationKey` 保存执行结果，关联/恢复时校验 `eventId`；清空、过期、账号切换与重新初始化同步处理。
- 系统分组 summary 在映射前过滤，不落库；真实子通知保留，双空子通知仍触发 `FIELDS_MISSING_PROTECTED + PROTECT`。

### 4.1 每日摘要（#79 的 B 协助补丁已实际生效）

- 使用 `intent|digest|<账号 SHA-256 前16字节hex>|<自然日>` 与原摘要 `eventId`；不复制原通知正文，只显示条数、应用数与日期。
- 下次计划日 `digest_due_date` 与账号级未完成日期 `digest_pending_dates` 分离；失败、`SKIPPED`、`UNSUPPORTED`、执行缺失或损坏待重试均保留日期。
- 只有匹配 `eventId` 的 `PUBLISHED`、已完成或确认无数据才清 pending；次日到点前/后均能补前一日，发布后不重发，次日独立；当天首次无归档后到归档仍可生成今日摘要。
- 进程/账号重启后 `unfinishedDates` 从当前账号保留的 Room DAILY_DIGEST 记录恢复未完成日期；只认当前账号哈希键或同库旧日期键，已匹配 `PUBLISHED` 才跳过。
- 清空历史会清两枚摘要标记；提醒时间修改保留历史待补。**已记录的非阻塞边界**：`setDailyDigest` 关闭与重新开启都会清 pending，若次日关开后又重新初始化账号，可能由 Room 恢复昨日；请 A 明确“关闭是否取消历史待补”，确保开关与重启口径一致并补回归。B/D/C 已将此记入最终待办。
- 闹钟为非精确 `setAndAllowWhileIdle`，进程存活另有到点 timer。跨日由 JVM 控时，模拟器验证预置旧记录后的重启恢复；进程被杀后由系统闹钟独立唤醒、长时后台与厂商 ROM 仍为 DEVICE_REQUIRED。

## 5. 演示数据

- `seedRules` 3 条：`seed-family` 家人消息必达（HUMAN_MESSAGE，PROTECT，priority 90）、`seed-logistics` 物流进度提醒（LOGISTICS，ALERT，priority 60）、`seed-promotion` 促销通知安静收纳（PROMOTION，keywords 优惠/促销，ARCHIVE，priority 40）。
- `FakeNotificationSource.samples(now)` 默认只返回三条：物流 `now`、促销 `now-1s`、真人消息 `now-2s`；六类场景使用 `create(scenario, sequence, now)` 或 `FakeNotificationTester.sendAll()` 遍历 OTP、FINANCE、LOGISTICS、HUMAN_MESSAGE、PROMOTION、MISSING_FIELDS。
- 「恢复演示数据」同一 Room 事务清空并重建当前账号规则与通知，不动账号登录状态。

## 6. 性能基线

2026-12-19 本机 JVM（Windows、JDK17、离线），200 条规则，预热200、采样500，`LocalDecisionService.decide`：

| 场景 | avg | p50 | p95 | p99 | 吞吐 |
| --- | --- | --- | --- | --- | --- |
| 命中（10/200匹配） | 26.7 µs | 18.6 µs | 27.7 µs | 61.3 µs | 37,393 次/秒 |
| 不命中（默认保护） | 9.8 µs | 9.6 µs | 11.0 µs | 11.8 µs | 101,889 次/秒 |

仅本地裁决，不含网络、云端与 Room；不能当作端到端延迟。

## 7. 验证基线

- 核心历史的 PR 证据仍对应各自 head；`#46/#67/#75` 合入后 main `6d59da55` 的 CI run `50962274032` verify、迁移成功，迁移 XML tests=3 failures=0 errors=0 skipped=0。
- `#80` 合入 `ed980e8` 后 main run `51607839465` 两项成功；`#84` 合入 `14793479` 后 main run `51817805781` 两项成功。
- **#79 最终候选 `79d4a355` 同版 CI run `52305450265`**：verify、data-migration-emulator、notification-emulator、verify-examples 共五项成功；通知制品 commit 与 head 一致，APK SHA-256 `a491fdf98de03517d8150e5c5c3ca0d453b3613410e32f0738adedfcdd51e0f1`；closure 9、draft-save 1、batch 1（20条，本次1943ms）、Restart 三进程场景各1；迁移3/3。
- B 对 `79d4a35` 正式复审 APPROVED（6531346506）：跨日失败/缺失恢复、旧 Room 无标记恢复、账号隔离、同事件已发布去重、当天晚到归档及 #84 保留均核对通过。C APPROVED（6546955264）：app 单测63/63、摘要14/14、文案8/8，API36 实测撤权后代理提醒失败详情、退出重进保持、恢复权限后健康状态3/6→5/6与“已提交系统”，附截图和演示录屏。D APPROVED（6543622131）：相关 JVM 183/183、控时复现 FAILED/UNSUPPORTED/执行缺失于次日补发且不重发，并核对制品；D 另记录开关边界见 §4.1。
- `#87` 是 B 对两处时钟抖动测试的独立修复（head `25401e17`，CI run `52692365435` 两项成功），仍 Draft，不属于冻结功能代码；`#86` 可选真实 HTTP 适配器更新到 `5537ef6a` 后 CI run `52782980279` 两项成功，仍 Draft、默认 Mock。D 用临时 JVM 组合验证 #79 ingress + #86 + #87 共191/191及本机 Spring 回环，仅记 FAKE_ONLY。
- **合并后最终 main 验证**：`main=c7ede18c054087d45ff740c5b93f69b3b8be9b80`。Android CI run `52792138512` success（verify×2、verify-examples、notification-emulator、data-migration-emulator）；Server CI run `52792138283` success；Contracts CI run `52792138239` success。该结果证明合并树 CI 通过，不替代真机验收。

## 8. 冻结与变更规则

- 冻结后共享语义（匹配、排序、时间窗、原因码、RiskGuard顺序、云端建议边界、确认门、数据库结构、通知首条/事件ID去重）不再口头修改；变更须同步 schema/样例、契约文档与测试并通知 C/D。
- 冻结后只接受 P0/P1 缺陷修复并重新跑同版回归。

## 9. 最终复核与未完成证据

| 项目 | 当前状态 |
| --- | --- |
| B/C/D 对 #79 最终候选三票 | **已完成**：B、D、C 均 APPROVED `79d4a35` |
| #79 实际合入与主线 CI | **已完成**：merge `c7ede18c…`；Android/Server/Contracts 全成功 |
| #77/#75/#67/#46/#80/#84 生效版本 | **已回填**：见文首实际合入版本，全部沿用到 `c7ede18c` |
| B-W3-02/#77文档收尾 | **已完成实际合入**：merge `a1d8092b…`；第52行 InMemory 措辞属非阻塞文档后续，不回退验收 |
| 摘要开关口径与回归 | **待 A 明确**：关闭是否取消历史待补；D/C 已标非阻塞 #79，但须在最终验收/后续修复中闭合或明确接受 |
| #87 测试稳定、#88 C 第二阶段 UI | 独立 Draft/Open；#88 当前 verify 红源于其旧基线缺 #87 修复，还需重跑及复核，不能用当前红版本当最终演示证据 |
| 真实 Android HTTP / 断网恢复 / 提醒次数 | **未完成**：#79 默认 Mock；#86 未正式接线，须 A/B 给出共同提交/APK，B/D 系统入口实测、D 按请求ID对账、C 补提示与录屏 |
| 灭进程后系统闹钟独立唤醒、长时后台、厂商 ROM、真机声振、真实模型权重 | **DEVICE_REQUIRED / 未验证**，不得用 JVM、Fake 或模拟器预置记录替代 |
| 最终文档复核 | **待办**：请 A/C/D 对本次最终回填快照复核；确认后由 A/B 决定去掉草稿并宣布正式冻结，B 不自行宣告 |

**结论**：本地核心代码、#79 监听整合及主线合并已经完成并可核对；本文件完成最终事实回填，但在 A/C/D 对最终快照复核前继续保持草稿，且不把 FAKE_ONLY、Mock、CI 或模拟器结果扩大为真实端云/真机验收。
