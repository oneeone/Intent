# A-W3-01 系统异常回归

基于 A-W2-03 的 Android 通知接入分支。实体设备行为依据后续设备证据标注 `DEVICE_REQUIRED`。

| 日次 | 场景 | 通过条件 | 测试入口 |
| --- | --- | --- | --- |
| 第1天 | 监听服务随宿主进程重建 | 强停后确认宿主进程退出，重新打开后验证新进程、原通知访问授权、实际监听连接和新通知的系统代理卡片。 | `restoreEnabledAfterProcessRestartThenPause` |
| 第1天 | 临时断线的界面反馈 | 注入监听断开和恢复状态，核对安全暂停提示、重连入口和恢复后的状态。 | `disconnectedListenerShowsRecoveryOnHealthScreen` |
| 第1天 | 撤权、重新授权 | 撤权停用保护。重新授权仍暂停，手动开启后恢复。撤权和暂停期间的通知不入库。 | `revokeAndGrantAgainKeepsProtectionPausedUntilUserEnables` |
| 第1天 | 应用进程和模拟器系统重启 | 恢复用户规则与历史去重，保留用户主动暂停设置。 | `NotificationRestartTest` |
| 第2天 | 同一个系统通知更新三次 | 一个通知键保留一条记录，事件 ID、原记录正文及执行结果保持一致。 | `duplicateSystemNotificationKeepsOneRecordAndExecution` |
| 第2天 | 标题和正文均为空 | 两个字段归一化为空字符串，统一裁决输出 `PROTECT`、`SAFETY_POLICY` 和 `FIELDS_MISSING_PROTECTED`。随后一条正常通知可继续处理。 | `missingSystemNotificationFieldsUseProtectionAndKeepListenerRunning` |
| 第2天 | 去重缓存淘汰与取消 | 缓存淘汰不释放正在处理的键，取消后允许重新处理同一个键。 | `NotificationIngressProcessorTest` |

GitHub Android CI 的 `notification-emulator` 使用独立的 Android 14 模拟器执行系统用例，并上传测试报告。JVM 用例由 `verify` 执行。在已启动的专用模拟器可从 `android/` 目录单独运行通知类测试：

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.oneeone.intent.NotificationClosureTest"
```

测试准备和收尾会重置专用模拟器中的 Intent 演示数据及通知访问设置。用例可供成员 B 核对 `notificationKey`、保护原因码和执行记录。第三周团队集成回归使用合并后的版本复核。
