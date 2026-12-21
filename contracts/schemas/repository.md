# IF-06 Repository 契约

最晚冻结：W1-D3
负责人：成员B
使用者：成员C

冻结后规则：C 只通过接口访问数据层，不直接触碰 DAO 或实体类。改动方法签名视为契约变更，需要同步更新本文档与 Fake 实现。

> 生效状态（2026-12-21）：`main` 为 `9ece1c23`（`#72` 刚刚合入；它是 C 侧页面/状态改动，不改变下面的依赖结论）。本文中由 `#75`（head `c9a2de9`）引入的规则/快照同一 Room 事务、schema 资产与迁移测试，以及由 `#79`（head `72291fb`）引入的监听入口查重语义，均**尚未合入 `main`**；相关段落按依赖标注，合入后再回填合并提交 SHA。`#79` 的验收提交目前也不包含 `#75`，两者不能混写成已经在 `main` 生效。

## 为什么是文档不是 schema

Repository 是 Kotlin 接口而不是 JSON 载荷，没有可校验的实例。这份文档代替 schema，锁定接口签名与语义。样例由 `android/core/data` 里的 `InMemoryRuleRepository` 与 `InMemoryNotificationRepository` 承担——它们就是 Fake 实现，C 可以直接用。

## RuleRepository

```kotlin
interface RuleRepository {
    fun observeRules(): Flow<List<Rule>>
    suspend fun save(rule: Rule)
    suspend fun delete(id: String)
}
```

| 方法 | 语义 |
|---|---|
| `observeRules()` | 返回全量规则流，按 `priority` 降序、`name` 升序。写入后流自动发射新值 |
| `save(rule)` | 按 `id` 插入或整体替换。`id` 相同视为同一条规则，不做字段级合并 |
| `delete(id)` | 按 `id` 删除，不存在的 id 静默忽略 |

`Rule` 的全部字段都会被持久化，包括 `timeWindow` 与 `exceptions`。这一点在 W1-D3 之前不成立，`RuleEntity` 缺少对应列，存下去会丢；已在本版修复。

## NotificationRepository

```kotlin
interface NotificationRepository {
    fun observeRecords(): Flow<List<NotificationRecord>>
    suspend fun getByEventId(eventId: String): NotificationRecord?
    suspend fun containsNotification(notificationKey: String): Boolean
    suspend fun save(record: NotificationRecord)
    suspend fun clear()
    suspend fun deletePostedBefore(cutoff: Long) // #79 新增的默认方法，尚未合入 main
}
```

| 方法 | 语义 |
|---|---|
| `observeRecords()` | 返回全量通知记录流，按决策时间倒序，最新在前 |
| `getByEventId(eventId)` | 按事件 ID 反查单条记录，未命中返回 `null`。同时存在多条时取决策时间最新的一条 |
| `containsNotification(notificationKey)` | 当前账号的仓储里该通知键是否已落库。接口带默认实现，扫当前仓储的全量流；`Room` 与 `InMemory` 覆盖成按主键单点查询。仓储自身不调用它拦截写入 |
| `save(record)` | 通用写入口：按 `notificationKey` 主键整条 upsert/覆盖。Room 用 `OnConflictStrategy.REPLACE`，InMemory 先过滤同键再追加；同一键再次 `save` 会把旧记录的 `eventId`、正文与裁决一并替换。本方法**不做**「保留首条」判断，也不写代理提醒执行结果 |
| `clear()` | 清空当前账号仓储的全部记录，用于「清空收纳箱」「清除本机数据」以及按时间清理的回退实现 |
| `deletePostedBefore(cutoff)` | 仅由 `#79` 引入、尚未合入 `main`：删除 `postedAtEpochMillis < cutoff` 的记录。接口默认实现扫描当前仓储后 `clear()` 再写回保留项，Room 覆盖为单条 `DELETE`，InMemory 覆盖为按时间过滤；供保留周期清理使用 |

**通知写入分两层，不能把仓储层当成监听去重：**

- **仓储层（通用 `save`）**：当前 `main`（`9ece1c23`）已具备。同键重复保存就是整条覆盖，是否保留首条由调用方决定。
- **监听主链路（`NotificationIngressProcessor`，由整合 PR `#79` 引入，尚未合入 `main`）**：在调用 `save` 之前，先用当前账号仓储的 `containsNotification(notificationKey)` 加内存中的在途/近期键查重。重复投递直接返回 `Duplicate`，不重新裁决、不 `save`、不重新执行代理提醒；因此首条记录、裁决与首份执行结果都被保留，后次投递的 `eventId`/正文不会生效。进程重启或处理器重建后内存为空，仍会先查库拒绝已落库的键；运行期清空或过期删除记录后，处理器同时清空近期键缓存。同键只更新正文不覆盖首条，属于待单独定义的行为。
- **执行结果**：代理提醒结果不存 `notifications` 表，而在 app 侧按「账号 + `notificationKey`」保存（`DecisionExecutionStore`）；展示和恢复时按记录的 `eventId` 校验，清空与过期时同步清理。它随监听链路一起由 `#79` 引入，不属于仓储接口。

`getByEventId` 的语义边界需要说明：它是按事件反查，不是按通知反查。若调用通用 `save` 覆盖了同键记录，旧 `eventId` 随之失效，用该 `eventId` 查返回 `null`。监听主链路走先查重再保存，同键重投不会覆盖首条，所以首条 `eventId` 仍可查到，后次投递的 `eventId` 没有落库、查不到；界面详情按 `notificationKey` 取记录，同一条记录的裁决与执行结果再用 `eventId` 对应。

## RuleSnapshotRepository

规则版本历史。只在保存规则成功后写入，不参与匹配，也不跟随规则删除。

```kotlin
interface RuleSnapshotRepository {
    fun observeHistory(ruleId: String): Flow<List<RuleSnapshot>>
    suspend fun getSnapshot(ruleId: String, version: Int): RuleSnapshot?
    suspend fun latestSnapshot(ruleId: String): RuleSnapshot?
    suspend fun latestSnapshotBefore(ruleId: String, beforeEpochMillis: Long): RuleSnapshot?
    suspend fun record(snapshot: RuleSnapshot)
}
```

| 方法 | 语义 |
|---|---|
| `observeHistory(ruleId)` | 该规则的全部快照，按 `version` 降序，同版本再按 `savedAtEpochMillis` 降序 |
| `getSnapshot(ruleId, version)` | 取指定版本，未命中返回 `null` |
| `latestSnapshot(ruleId)` | 取版本号最大的一条 |
| `latestSnapshotBefore(ruleId, beforeEpochMillis)` | 取该规则在给定时刻（含）之前最近保存的一条快照，不存在返回 `null`。排序按 `savedAtEpochMillis` 降序，同一毫秒内再按 `version` 降序；用于还原某条通知决策当时生效的规则，解释页与纠错页使用 |
| `record(snapshot)` | 写入一条快照。`(ruleId, version)` 已存在时整体覆盖，不并列两条 |

`RuleSnapshot` 是 `Rule` 加 `savedAtEpochMillis`，主键语义为 `(ruleId, version)`。同一版本重复保存时覆盖，是为了避免「版本号没涨、内容被改过」的规则在历史里出现两份互相矛盾的同版本记录。

写快照由 `SnapshottingRuleRepository` 装饰器完成，包在 `RuleRepository` 外面：先落当前规则，再写快照。**下面这段是 `#75`（head `c9a2de9`）合入后的口径，截至 2026-12-21 尚未生效**：Room 装配（`AccountStores.open`）给装饰器传 `inTransaction = { block -> database.withTransaction { block() } }`，两次写在同一事务里，任一失败整体回滚，不会出现「规则是新版、历史少一条」的撕裂；内存仓储与单元测试走默认实现（直接执行、不开启事务）。`main`（`9ece1c23`）当前的 Room 装配还没有传这个参数，`#79`（`72291fb`）也仍是未传的旧装配，两次写不在同一事务；`#75` 合入后再把本段改为生效描述并回填合并提交 SHA。

`version` 由调用方递增（`MainViewModel.updateRule` 是 `rule.copy(version = rule.version + 1)`），`SnapshottingRuleRepository` 只照抄传入的 `Rule`，不替调用方改版本号。原地 `save` 同一个 `version` 会覆盖该版本的快照，表现为历史没有新增一条，这一点符合主键语义。

删除规则不级联删除快照，`rule_snapshots` 没有外键。历史一旦产生就不再变动，这是回溯的前提。

## 两种实现

| 实现 | 用途 | 数据存活 |
|---|---|---|
| `InMemoryRuleRepository` / `InMemoryNotificationRepository` / `InMemoryRuleSnapshotRepository` | C 的 Fake 基线与单元测试 | 进程内存，重启即失 |
| `RoomRuleRepository` / `RoomNotificationRepository` / `RoomRuleSnapshotRepository` | 正式数据层 | Room 数据库 |

两者行为必须一致：排序规则、去重键、空值处理都对齐。C 在 Fake 上开发，切到 Room 时不应出现行为差异。快照的排序与覆盖规则集中在 `RuleSnapshotHistory`，两条实现共用同一份逻辑，避免各写一遍 SQL 与列表操作。

## 当前边界

- 还没有分页。C 已确认首批数据量不大，暂不需要；后续若需要，新增方法而不是改 `observeRecords` 签名
- 规则列表按启用状态筛选由 C 在界面层完成，DAO 不提供该过滤
- 快照查询只做规则维度：按 `ruleId` 列历史、按 `(ruleId, version)` 取单条、取最新、取给定时刻之前最近一条。C 确认界面按规则看历史，不做全局时间轴，因此不提供按时间段列快照列表、分页与自定义排序；快照条数少，全量返回
- 数据库版本当前为 4，`rules`、`notifications`、`rule_snapshots` 三张表。v3 → v4 的迁移与统一入口 `buildIntentDatabase` 已就绪，app 侧接入在 `#42`。**schema 资产、迁移测试与迁移 CI 依赖 `#75`，尚未合入 `main`**：四个版本的 schema 资产（`android/core/data/schemas/com.oneeone.intent.data.IntentDatabase/{1,2,3,4}.json`）、`IntentDatabaseMigrationTest` 与 CI 的 `data-migration-emulator`（Android 34 模拟器上执行 v1/v2/v3 → v4）都在 `#75`（head `c9a2de9`）里，`main`（`9ece1c23`）和整合验收提交 `#79`（`72291fb`）都还没有这些内容；`#75` 合入后回填合并提交 SHA，再改为已生效描述
- `rule_snapshots` 目前只有 `savedAtEpochMillis` 单列索引，`(ruleId, savedAtEpochMillis)` 复合索引尚未添加（`latestSnapshotBefore` 按 `ruleId + savedAt <=` 查，快照很多时会退化为扫该规则的分区）；需要时随下一次数据库版本升级补，不单独改 v4 结构

## W1-D3 确认结果

C 于 W1-D3 回复如下，据此冻结：

1. 分页：暂不做，数据量不大
2. 规则列表按启用状态筛选：需要，在界面层实现
3. 通知详情按 `eventId` 反查：需要，已新增 `getByEventId(eventId)`

三条确认中第 3 条产生了接口扩充。`getByEventId` 属新增方法，`observeRecords` 签名未变，符合「冻结后允许追加」的规则。
