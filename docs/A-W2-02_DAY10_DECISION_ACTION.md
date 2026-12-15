# A-W2-02 第十天：通知决策执行与结果记录

监听通知经本地规则和安全保护裁决。首次处理成功后，应用先保存原始判断记录，再尝试本地动作，最后把执行结果和该通知一起写入本机记录。重复回调在去重入口退出。监听器跳过 Intent 自己发布的通知，避免循环提醒。

| 最终动作 | 当前 Android 行为 |
| --- | --- |
| `PROTECT`、`ALERT` | 在保护开启、监听可用、系统允许发送时，通过 Intent 自有通道尝试补发代理提醒 |
| `SILENCE`、`ARCHIVE`、`DEFER` | 记录裁决并保留原通知，执行状态记为跳过 |

代理提醒只展示通用提示，原通知的标题和正文保存在原有记录中。运行状态页提供「管理代理提醒权限」入口。Android 的通知许可、通道与勿扰设置仍控制最终的展示和声音。当前系统能力等级为 `DEVICE_REQUIRED`，Fake 单测覆盖代理发布、无需提醒、暂停、监听中断、权限不足和发布失败。

## 成员 B、C 对接

- B 继续提供 `LocalDecisionService.decide` 的最终 `DecisionResult`。执行层继承 `action` 和 `source`，按 `eventId` 关联执行记录。
- C 可从 `MainViewModel.decisionExecutions` 用 `record.envelope.eventId` 查询 `DecisionExecutionResult`。状态为 `PUBLISHED`（提交给系统）、`SKIPPED`（跳过）、`UNSUPPORTED`（能力不可用）或 `FAILED`（发布失败）。`reason` 可用于展示原因。旧记录或手动添加的记录可能没有执行结果。
- 详情页按事件 ID 查询并展示代理提醒执行结果。在 `PUBLISHED` 状态下，页面显示「已提交系统」。权限撤销与恢复的完整验收属于 A-W2-03。

## 第四天联调验证

`NotificationClosureTest` 在专用模拟器上连续执行三轮。每轮从 Android shell 发布一条合成验证码和一条合成促销通知，经过系统监听、统一裁决、动作执行和本地保存。测试核对验证码记录的安全层来源、代理卡片和详情展示，并核对促销记录为收纳且跳过代理提醒。

GitHub Android CI 的 `notification-emulator` 作业运行该测试并上传报告。在本地专用 API 34 模拟器可运行：

```powershell
cd android
.\gradlew.bat :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.oneeone.intent.NotificationClosureTest"
```

测试会重置专用模拟器上的 Intent 演示数据。运行前请使用独立模拟器。
