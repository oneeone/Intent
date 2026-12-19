# A-W1-03 系统能力与健康状态移交说明

## 1. 交付范围

成员 A 第 1 周第 5 至 7 天交付以下系统接入基线：

- `PlatformCapability`：业务层使用的统一系统能力接口。
- `AndroidPlatformCapability`：读取通知访问、监听连接、通知发送和勿扰策略权限的 Android 实现。
- `FakePlatformCapability`：无需真机即可切换权限、连接和辅助能力状态的联调实现。
- `HealthStateReducer`：Android 与 Fake 共用的健康状态判定规则。
- `ProxyAlertPublisher`：代理提醒发布端口及 Android/Fake 实现。
- 运行状态页接入真实 `HealthState`，不再用 Fake 状态冒充系统授权结果。

## 2. 给成员 C 的对接方式

界面只消费 `PlatformCapability.healthState`，不要在页面中重复推断系统状态。应用当前由
`MainViewModel.healthState` 暴露该状态，并在通知监听连接变化、应用回到前台和用户手动刷新时更新。

状态含义如下：

| `AppRunState` | 页面含义 | 建议操作 |
| --- | --- | --- |
| `UNCONFIGURED` | 未授予通知访问权限 | 展示授权入口 |
| `READY_PAUSED` | 权限已具备，但用户未开启保护 | 展示“开启保护” |
| `RUNNING` | 声明的系统能力全部可用 | 展示正常运行 |
| `DEGRADED` | 核心监听可用，辅助能力缺失 | 展示限制说明，允许核心链路继续运行 |
| `DANGER_PAUSED` | 用户已开启保护，但监听服务断开 | 展示安全暂停和恢复提示 |

页面必须同时展示 `verificationLevel`：

- `FAKE_ONLY`：仅验证 Fake 状态流转。
- `EMULATOR_VERIFIED`：已在模拟器验证，但仍有设备差异。
- `DEVICE_REQUIRED`：代码已接入系统 API，当前没有真机证据。
- `DEVICE_VERIFIED`：完成真机复核后才能使用。

## 3. Fake 联调入口

测试或预览中可构造 `FakePlatformCapability`，再调用 `updateSnapshot()` 模拟以下场景：

- 通知访问未授权；
- 已授权但监听断开；
- 通知发送权限关闭；
- 代理提醒不可用；
- 全部能力可用。

Fake 与 Android 对代理提醒采用相同输入约束：标题或内容为空时返回可恢复失败，且不会调用底层发布器。

## 4. 能力边界

- AOSP 没有稳定的“通知到达前预静音”公共 API，`preSilenceAvailable` 当前固定为 `false`。
- 代理提醒只证明应用具备再次发布提醒的代码路径，不等价于系统级预静音。
- 团队当前没有真机，Android 实现统一标记为 `DEVICE_REQUIRED`，不得写成“真机验证通过”。
- 厂商 ROM 对通知监听、后台存活和提醒策略可能有额外限制，留到后续真机任务验证。

## 5. 第七天验收清单

- [x] Android 与 Fake 实现均通过 `PlatformCapability` 替换。
- [x] 健康状态由同一纯 Kotlin reducer 生成。
- [x] C 的运行状态页面可直接消费真实 `HealthState`。
- [x] 权限、监听断开、降级、正常运行和限制去重均有单元测试。
- [x] 代理提醒成功、非法输入和能力不可用路径均有单元测试。
- [x] 明确记录无真机和 AOSP 预静音限制。

本地/CI 验收命令：

```powershell
cd android
.\gradlew.bat :core:system:test :app:compileDebugKotlin :feature:health:compileDebugKotlin
```

## 6. 复审修订记录

- `8ddf8be`：用户点击保护开关时先刷新真实系统能力。通知访问权限未授予时只提示授权，不再把当前状态误判为“关闭保护”并继续执行切换。
- 该修订保持 `FakePlatformCapability` 的联调入口不变，页面仍只读取 `MainViewModel.healthState`。
- 当前验证等级仍为 `DEVICE_REQUIRED`。本次复审没有真机证据，Android CI 结果以 GitHub Actions 为准。
