# A-W2-01 第八天：监听接入规则引擎

## 1. 本日交付

真实 `NotificationListenerService` 的标准化结果已接入本地决策主链路：

```text
StatusBarNotification
  -> NotificationMapper
  -> NotificationEventBus
  -> NotificationIngressProcessor
  -> LocalDecisionService（RuleEngine + RiskGuard）
  -> NotificationRepository
  -> 收纳箱状态流
```

`NotificationIngressProcessor` 是监听接入的唯一编排入口。A 只负责调用 B 已冻结的
`LocalDecisionService.decide(envelope, rules)`，不自行组合规则引擎与安全层，也不修改规则匹配、
冲突排序、安全保护和原因码语义。

## 2. 去重口径

- 去重键：`NotificationEnvelope.notificationKey`。
- 同一通知即使重投时生成了不同 `eventId`，也只判断和保存一次。
- 处理器先检查近期键缓存，再检查 Repository 已保存记录；进程或处理器重建后仍能识别重复通知。
- 互斥区只保护去重键的检查、占用与释放，不包含规则判断和 Repository 写入；不同通知可以并行处理。
- 默认保留最近 512 个通知键，超过后淘汰最早的键，避免集合无限增长。
- 保存失败时撤销去重标记，下一次系统回调可以重新处理，避免“失败一次永久丢失”。
- Repository 仍保留按 `notificationKey` 覆盖的最终防线，但正常重复回调不会再次调用规则引擎。

## 3. 事件缓冲

通知事件总线使用容量为 64 的 `Channel`。监听服务先于界面启动时，订阅建立前到达的事件会暂存在队列中，
不再使用 `SharedFlow(replay=0)` 直接丢弃。该队列设计为单消费者，当前唯一消费者是本地通知处理链路。

## 4. 与成员 B 的接口边界

成员 A 依赖：

- `LocalDecisionService.decide(NotificationEnvelope, List<Rule>): DecisionResult`
- `Rule`、`DecisionResult` 和原因码的冻结语义
- `NotificationRepository.save(NotificationRecord)`

成员 A 保证：

- 传入的是 Mapper 生成的冻结版 `NotificationEnvelope`；
- 规则判断后必经 `RiskGuard`，验证码、金融和字段缺失等安全场景不能被普通规则降级；
- 重复通知不会重复调用 B 的规则入口；
- `DecisionResult.eventId` 与本次通知事件一致后再保存。

## 5. 测试证据

新增测试覆盖：

1. 监听结果可以命中规则并保存 `DecisionResult`；
2. OTP 即使命中收纳规则也会被安全保护；
3. 同一 `notificationKey` 的顺序重投只判断一次；
4. 八个并发重复回调只有一个通过；
5. 保存失败后同一通知可以重试；
6. 订阅建立前发布的监听事件不会丢失；
7. 处理器重建后会依据 Repository 历史记录继续去重；
8. 不同通知不会因某一条 Repository 写入而被全局互斥锁阻塞。

## 6. 当前边界

- 本日只完成“监听、判断、保护、保存”，尚不执行 `DecisionAction` 对应的代理提醒等系统动作；动作执行属于 A-W2-02。
- 团队没有真机，本次通过纯 Kotlin/JVM 测试和 Android CI 验证代码链路，不声明真机监听已验证。
- AOSP 和厂商 ROM 的后台存活、批量突发通知能力留到后续异常与批量测试任务验证。
