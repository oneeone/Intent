# B-W3-02 数据库迁移清理与性能统计

## 1. Room schema 快照（android/core/data/schemas）

`IntentDatabase` 已开 `exportSchema = true`，本机缺 Android SDK 跑不了 KSP，所以 schema 是在 CI 上导出的。
四个版本各自在对应历史提交的代码树上导出，再由 Room 编译器的 schema 校验对齐：

| 版本 | 导出时的代码 | 表 | identityHash |
| --- | --- | --- | --- |
| 1 | `4745a3f` | `rules`（九列） | `9cce58c930ef82422fa04636d777ccf0` |
| 2 | `92c5222` | `rules`（加时间窗、例外七列） | `e33f9fcea83655572bf592e6566f3295` |
| 3 | `29906ce` | `rules`、`notifications` | `ef22dcdfd6ded0a77429610314459668` |
| 4 | `e84a3ca` | `rules`、`notifications`、`rule_snapshots` | `dba1402f991ddd4231d5ee9aed608995` |

导出后放在 `android/core/data/schemas/com.oneeone.intent.data.IntentDatabase/{1,2,3,4}.json`。
导出用的临时 workflow 只在临时分支上用过，没有进仓库。

## 2. 迁移测试（androidTest）

`android/core/data/src/androidTest/.../IntentDatabaseMigrationTest.kt`，用 `MigrationTestHelper`：

- `migrateFrom1To4KeepsLegacyRuleAndFillsDefaults`：v1 的九列规则升到 v4，原字段不变，v2 新列取默认值（无时间窗、无例外），`notifications`、`rule_snapshots` 为空；
- `migrateFrom2To4KeepsTimeWindowAndExceptions`：v2 的时间窗（22:00–07:00、FRIDAY）与例外四列原样保留；
- `migrateFrom3To4KeepsNotificationsAndStartsEmptySnapshotHistory`：v3 的通知记录 18 列全部保留；升级前没有快照，v4 不补历史。

每个用例结束由 `runMigrationsAndValidate` 用导出的 `4.json` 校验最终表结构，对不上直接失败。

跑法：`:core:data:connectedDebugAndroidTest`（需模拟器/设备；CI 的 `data-migration-emulator` job 用 Android 34 跑）。
`core:data` 的配置：`testInstrumentationRunner = androidx.test.runner.AndroidJUnitRunner`，
`androidTest` assets 指向 `schemas/`，依赖 `androidx.test:runner 1.6.2`、`androidx.test.ext:junit 1.2.1`、`androidx.room:room-testing 2.7.1`。

## 3. 规则与快照同一事务

`SnapshottingRuleRepository` 增加 `inTransaction` 参数（默认直接执行，供内存仓储与单测用）：

- Room 装配（`AccountStores.open`）传 `database.withTransaction { block() }`；
- `save(rule)` 里 `delegate.save(rule)` 与 `snapshots.record(RuleSnapshot(...))` 在同一个事务里，要么都成功要么都回滚；
- 内存实现仍保持「先写规则、再写快照」，行为不变；新增两条单测：写入顺序在 `inTransaction` 内、快照写入失败时异常向外抛。

## 4. 规则性能统计（纯 JVM 基准）

`core/decision/src/test/.../RuleDecisionPerformanceTest.kt`，`LocalDecisionService`（`RuleEngine` + `RiskGuard` 组合），
200 条规则，预热 200 次后采样 500 次，单次 `decide(envelope, rules)` 的耗时（µs）：

| 场景 | avg | p50 | p95 | p99 | 吞吐 |
| --- | --- | --- | --- | --- | --- |
| 命中（200 条里 10 条匹配，命中后按优先级/版本排序） | 26.7 | 18.6 | 27.7 | 61.3 | 37,393 次/秒 |
| 不命中（走默认保护） | 9.8 | 9.6 | 11.0 | 11.8 | 101,889 次/秒 |

以上为本机（Windows、JDK 17、`--offline` 测试 JVM）2026-12-19 的一次实测，同一测试在 CI 的 `verify` 也会重新跑并打印同样一行；
断言只设了 5ms 的宽松上限（拦截毫秒级爆炸），不做硬性性能门禁。
