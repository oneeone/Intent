# A-W3-02 批量通知诊断与模拟器固化

## 固定验证环境

- Android AOSP API 34，x86_64，`reactivecircus/android-emulator-runner@v2`。
- Android SDK 35、Build Tools 35.0.0、JDK 17。
- 每次演示前执行 `scripts/run_intent_demo.ps1`，脚本清理 Intent 数据，授予通知发送权限和通知访问权限，再启动应用。
- 结果只代表 AOSP 模拟器验证。厂商 ROM、锁屏、后台保活和实体设备通知声音仍标记 `DEVICE_REQUIRED`。

## 批量回归

`NotificationBatchTest` 通过 Android shell 连续发布 20 条带验证码信号的合成通知，等待全部进入本机记录后核对：

- 20 条记录均完成本地裁决和代理提醒执行。
- `notificationKey` 唯一，收纳箱没有重复记录。
- 全部记录最终动作为 `PROTECT`，执行状态为 `PUBLISHED`。
- 测试输出 `INTENT_BATCH_DIAGNOSTICS count=20 elapsedMs=<value>`，用于和 B 的处理耗时统计对照。

## 系统诊断

`SystemDiagnostics.capture` 输出当前 `HealthState`、保护开关、通知访问、监听连接、通知发送、代理提醒可用性、验证等级和限制列表。诊断报告不包含通知标题、正文、账号标识或设备唯一标识。

## 运行入口

```powershell
cd android
.\gradlew.bat :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.oneeone.intent.NotificationBatchTest"
```

GitHub Android CI 的 `notification-emulator` 作业继续执行异常回归、批量回归和重启回归，并上传测试报告。发布候选使用固定模拟器镜像、应用版本、测试数据和脚本，不在演示时临时修改权限或规则。
