# A-W2-01 第二周第二天：监听规则链路收口

## 1. 本日目标

对第八天完成的“系统通知监听 → 本地规则判断 → 安全保护 → Repository 保存”链路进行复核，落实成员 B 的评审意见，并提交 A-W2-01 复验。

## 2. 评审意见与处理结果

| 成员 B 的意见 | 处理结果 | 验证方式 |
| --- | --- | --- |
| 主链路应统一使用 `LocalDecisionService`，不能由 A 自行组合 `RuleEngine` 与 `RiskGuard` | `NotificationIngressProcessor`、真实监听入口、模拟通知和初始样例均改用 `LocalDecisionService.decide` | 处理模块单测、Android CI |
| 仅依赖 512 项内存缓存，处理器或进程重建后会丢失去重状态 | 处理前同时查询 Repository 历史记录；已有相同 `notificationKey` 时直接返回 `Duplicate`，不再裁决和保存 | 新增“处理器重建后仍去重”单测 |
| 全局互斥锁包住 Repository 写入，不同通知会相互阻塞 | 互斥锁仅保护近期键的检查、占用、释放与裁剪；裁决和保存可并行执行 | 新增“不同 key 可并行进入 save”单测 |

## 3. 冻结口径

- 规则与安全保护的统一入口：`LocalDecisionService.decide(NotificationEnvelope, List<Rule>)`。
- 重复通知判定键：`NotificationEnvelope.notificationKey`；`eventId` 仍表示单次通知事件。
- 同一处理器内的并发重复回调由近期键占用拦截。
- 处理器重建后的重复回调由 Repository 已保存记录拦截。
- 保存失败会释放近期键，允许下一次系统回调重试。
- A 不修改成员 B 已冻结的规则匹配、冲突排序、安全策略及原因码语义。

## 4. 验收清单

- [x] 真实监听事件进入 `NotificationIngressProcessor`。
- [x] 主链路统一调用 `LocalDecisionService`。
- [x] 同一 `notificationKey` 顺序重复只处理一次。
- [x] 同一 `notificationKey` 并发重复只处理一次。
- [x] 处理器重建后仍依据 Repository 历史记录去重。
- [x] 不同 `notificationKey` 不被全局互斥锁串行阻塞。
- [x] 保存失败后允许重试。
- [x] 不修改 `NotificationEnvelope`、`DecisionResult` 与 `NotificationRepository` 接口。
- [ ] GitHub Android CI 通过后，由成员 B 完成复验。

## 5. 当前边界

- 本交付只完成监听、裁决、安全保护、去重与保存，不执行 `DecisionAction` 对应系统动作；动作执行属于 A-W2-02。
- 团队无实体真机，无法验证厂商 ROM 的通知监听、后台存活和系统权限行为；当前验证等级保持 `DEVICE_REQUIRED`。
- PR #39 目前依赖 PR #37。PR #37 合并后，应将 PR #39 的目标分支从 `feat/A-W1-03-system-health` 改为 `main`，再完成最终合并。
