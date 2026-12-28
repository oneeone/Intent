# 成员 A 通知主线整合

关联任务为 A-W1-02、A-W1-03、A-W2-01、A-W2-02、A-W2-03、A-W3-01 与 A-W3-02。

| 原 PR 与提交 | 迁移内容及原审查记录 |
| --- | --- |
| [#37](https://github.com/oneeone/Intent/pull/37) · [`5da29ad`](https://github.com/oneeone/Intent/commit/5da29ad) | 通知映射、信封契约和系统能力探测 |
| [#39](https://github.com/oneeone/Intent/pull/39) · [`3f9fde2`](https://github.com/oneeone/Intent/commit/3f9fde2) | 监听进入 `LocalDecisionService`，仓储查重与失败释放 |
| [#40](https://github.com/oneeone/Intent/pull/40) · [`fbf151c`](https://github.com/oneeone/Intent/commit/fbf151c) | 代理提醒以及 `notificationKey` 和 `eventId` 的关联约定 |
| [#47](https://github.com/oneeone/Intent/pull/47) · [`088a180`](https://github.com/oneeone/Intent/commit/088a180) | 授权、监听连接、个人开关和恢复行为 |
| [#68](https://github.com/oneeone/Intent/pull/68) · [`e280d94`](https://github.com/oneeone/Intent/commit/e280d94) | Android 14 AOSP 回归，原分支 [运行记录](https://github.com/oneeone/Intent/actions/runs/50498483431) |

## 复核范围

- **B** 核对信封字段、同键保留首条记录、当前账号的规则和 Room 仓储、清空与过期时同步清理执行结果。执行结果按账号和通知键保存，恢复时校验事件 ID。
- **C** 核对首页和体检页的授权与连接状态、撤权后重新授权仍需手动开启、临时断连保留开启意图、详情页显示同一条记录的裁决理由与执行结果。
- **汇总通知**使用 `intent|digest|<账号摘要值>|<自然日>` 作为稳定键，兼容同账号库里的旧日期键。提醒仅展示日期、收纳条数与应用数。每个账号分别保存下次计划日和未完成日期。发送失败、能力不可用、跳过或执行结果缺失时继续保留待补日期。匹配通知键和事件 ID 的 `PUBLISHED` 结果会阻止再次发布。没有归档内容时结束本次检查，当天稍后新增归档仍可生成摘要。
- **跨日恢复**基于 [#85](https://github.com/oneeone/Intent/pull/85) 的补丁。重启或换号时从当前账号保留的 Room 记录找回执行未完成的摘要。刷新时按日期补发，前一天与当天独立。清空历史时同步清理待补日期。系统通知发布和本地结果保存之间若进程中断，重试会复用提醒标签，无法保证系统只发出一次声振。

## 整合版验收证据

Android CI 的 `verify` 构建应用 APK 和测试 APK。后续 `notification-emulator` 使用同一次构建的这两个 APK，在 Android 14 AOSP 模拟器上检查三轮促销与验证码闭环、重复投递、两个账号使用同一通知键、撤权和恢复、重启和重启后的暂停状态、双空字段以及 20 条合成通知。

回归产物 `notification-emulator-results` 含提交 SHA、应用 APK 的 SHA-256、用例输出和批量诊断。批量诊断记录状态、能力与合成通知耗时，不记录标题或正文。还需核对同一整合提交的 `verify-examples`。旧分支的运行记录仅供定位原始用例。

`DailyDigestBuilderTest` 用固定时间验证次日 08:50、09:01 与恢复后的重复刷新。重启测试预置一条前一天的 Room 摘要，删除待补标记和执行结果，校验新进程能找回原事件。进程存活期间的定时用例只能证明到点处理。系统使用非精确闹钟，进程终止后由闹钟独立唤醒仍待专项验证。

厂商 ROM 的预静音、通知的真实声音与振动、锁屏和后台保活保持 `DEVICE_REQUIRED`。重复投递继续保留首条裁决与执行结果。同键正文更新留待 A、B 确认行为后处理。

整合 PR 通过 CI 和跨模块评审并合入后，在旧 PR 留下替代链接。
