# A-W2-01 第八天：监听接入规则引擎

## 1. 本日交付

真实 `NotificationListenerService` 的标准化结果已接入本地决策主链路：

```text
StatusBarNotification
  -> NotificationMapper
  -> NotificationEventBus
  -> NotificationIngressProcessor
  -> RuleEngine
  -> RiskGuard
  -> NotificationRepository
  -> 收纳箱状态流
```

`NotificationIngressProcessor` 是本链路的唯一编排入口。A 只负责调用 B 已冻结的
`RuleEngine.decide(envelope, rules)`，不修改规则匹配、冲突排序和原因码语义。

## 2. 去重口径

- 去重键：`NotificationEnvelope.notificationKey`。
- 同一通知即使重投时生成了不同 `eventId`，最近窗口内也只判断和保存一次。
- 去重、判断、安全保护和保存由同一互斥区串行完成，避免并发回调穿透。
- 默认保留最近 512 个通知键，超过后淘汰最早的键，避免集合无限增长。
- 保存失败时撤销去重标记，下一次系统回调可以重新处理，避免“失败一次永久丢失”。
- Repository 仍保留按 `notificationKey` 覆盖的最终防线，但正常重复回调不会再次调用规则引擎。

## 3. 事件缓冲

通知事件总线使用容量为 64 的 `Channel`。监听服务先于界面启动时，订阅建立前到达的事件会暂存在队列中，
不再使用 `SharedFlow(replay=0)` 直接丢弃。该队列设计为单消费者，当前唯一消费者是本地通知处理链路。

## 4. 与成员 B 的接口边界

成员 A 依赖：

- `RuleEngine.decide(NotificationEnvelope, List<Rule>): DecisionResult`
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
6. 订阅建立前发布的监听事件不会丢失。

## 6. 当前边界

- 本日只完成“监听、判断、保护、保存”，尚不执行 `DecisionAction` 对应的代理提醒等系统动作；动作执行属于 A-W2-02。
- 团队没有真机，本次通过纯 Kotlin/JVM 测试和 Android CI 验证代码链路，不声明真机监听已验证。
- AOSP 和厂商 ROM 的后台存活、批量突发通知能力留到后续异常与批量测试任务验证。
