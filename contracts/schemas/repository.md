# IF-06 Repository 契约

最晚冻结：W1-D3
负责人：成员B
使用者：成员C

冻结后规则：C 只通过接口访问数据层，不直接触碰 DAO 或实体类。改动方法签名视为契约变更，需要同步更新本文档与 Fake 实现。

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
    suspend fun save(record: NotificationRecord)
    suspend fun clear()
}
```

| 方法 | 语义 |
|---|---|
| `observeRecords()` | 返回全量通知记录流，按决策时间倒序，最新在前 |
| `getByEventId(eventId)` | 按事件 ID 反查单条记录，未命中返回 `null`。同时存在多条时取决策时间最新的一条 |
| `save(record)` | 按 `notificationKey` 去重写入。同一条通知重投时 `eventId` 可能变化，但 `notificationKey` 稳定，因此以后者为准 |
| `clear()` | 清空全部记录，用于设置页的「清空收纳箱」 |

`getByEventId` 的语义边界需要说明：它是按事件反查，不是按通知反查。同一通知被系统重投后，旧记录会被 `save` 按 `notificationKey` 覆盖，旧 `eventId` 随之失效，用该 `eventId` 调用本方法返回 `null`。这是去重策略的直接后果，不属于异常。界面侧若持有列表项实时刷新的 `eventId`，不会遇到这种情况。

## 两种实现

| 实现 | 用途 | 数据存活 |
|---|---|---|
| `InMemoryRuleRepository` / `InMemoryNotificationRepository` | C 的 Fake 基线与单元测试 | 进程内存，重启即失 |
| `RoomRuleRepository` / `RoomNotificationRepository` | 正式数据层 | Room 数据库 |

两者行为必须一致：排序规则、去重键、空值处理都对齐。C 在 Fake 上开发，切到 Room 时不应出现行为差异。

## 当前边界

- 还没有分页。C 已确认首批数据量不大，暂不需要；后续若需要，新增方法而不是改 `observeRecords` 签名
- 规则列表按启用状态筛选由 C 在界面层完成，DAO 不提供该过滤
- 还没有按条件查询。`B-W2-02` 要加「规则快照、历史查询」，届时会新增方法，本文档同步更新
- 数据库版本当前为 3，`rules` 与 `notifications` 两张表。迁移在 `B-W3-02` 补齐

## W1-D3 确认结果

C 于 W1-D3 回复如下，据此冻结：

1. 分页：暂不做，数据量不大
2. 规则列表按启用状态筛选：需要，在界面层实现
3. 通知详情按 `eventId` 反查：需要，已新增 `getByEventId(eventId)`

三条确认中第 3 条产生了接口扩充。`getByEventId` 属新增方法，`observeRecords` 签名未变，符合「冻结后允许追加」的规则。
