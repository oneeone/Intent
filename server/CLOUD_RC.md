# D-W3-03 云端发布候选与演示记录

## 12 月 25 日候选基线（D-W3-03 / DEL-D04）

服务端 [#82](https://github.com/oneeone/Intent/pull/82) 的代码版本为 `95526fb`，依赖 #81 和 #76。演示固定使用 `mock / intent-mock-1 / prompt-v1 / Schema 1.0`，无外部推理调用。本机服务可单独演示。整合版仍在复审，尚未正式冻结或通过端云整体验收。

- 12 月 25 日本机复验服务端 `95526fb`，Maven 离线 local-demo verify 95/95，无跳过。按下文运行两种模式，503 降级、恢复后 429 与 Retry-After、独立分类、验证码及脱敏卡号保护、日志和停服探测均通过。
- [main ed980e8](https://github.com/oneeone/Intent/commit/ed980e8e20f5bcb4715da8b8f30d7a1064f9c9db) 已合入 #80。[#79 候选 6da6dff](https://github.com/oneeone/Intent/commit/6da6dff8aec4f6319cf6d23caf46f8abaa99edea) 已包含该基线，尚未合入 main。#84 的无网络响应文案修复尚未包含在该 APK 中。
- [Android CI 51612614627](https://github.com/oneeone/Intent/actions/runs/51612614627) 在 Android 14 AOSP（API 34，x86_64）上通过通知回归 14 项（草稿 1、闭环 9、批量 1、重启 3），其中批量用例投递 20 条。Room v1/v2/v3 到 v4 迁移 3 项通过。结果仅对应上述候选，APK SHA-256 为 `69b4abeed7cc002aec9c44d5310358bec77e1f69467049ac7676fc8136f06911`。
- [B 的复审](https://github.com/oneeone/Intent/pull/79#pullrequestreview-6498542953) 指出每日摘要失败或执行结果缺失时，跨日补偿仍有缺口。待 A 修复并复验，C 补权限拒绝与整合录屏，B、D 对照最终提交复核。
- Android 使用 `MockCloudGateway`。脚本化网关、本机回环 HTTP 与临时 JVM 适配器均按 Mock / FAKE_ONLY 记录。正式 Android HTTP 接入、端侧 Retry-After、手机断网恢复、真实模型及整合录屏仍待验证。厂商 ROM、真机声振、锁屏和长期保活均为 DEVICE_REQUIRED。

## 复现与回退

按 [本机说明](LOCAL_DEMO.md) 准备环境，在 server 下依次执行。脚本只探测自身临时端口，保留主机网络设置。

```powershell
.\mvnw.cmd -Plocal-demo verify
.\check-demo.ps1 -Unavailable
.\check-demo.ps1
Get-FileHash .\target\intent-local-demo.jar
```

启动失败先核对 JDK 和 profile，检查 target 下本轮日志。演示故障时停止本轮进程，重启同版本，重新注册合成账号。内存库不会保留前一轮数据。无法恢复时展示离线用例并标明验证范围。

## 12 月 22 日历史验证

服务端代码 `9d9d130`，基于 #81 `bad5ece`、#76 `3639b99`，包含 #36 `e5f235e` 的可选条件修复。当日 Jar SHA-256 为 `975D61A922716A216DC5AE783629E33D898114EBE7D1A279A5BE11FB4C53058C`，仅供核对当日文件。以下记录中的分支状态均以当日为准。

| 证据 | 实测结果 | 边界 |
| --- | --- | --- |
| 本机 Maven verify | 93 项通过，无失败、错误或跳过 | Windows、JDK 27、目标 21 |
| 临时工作树加入 main 6d59da55 与 #24 2228a75 | 116 项服务端测试通过 | 含鉴权回归，仅本地试合并 |
| [评测记录](MODEL_EVALUATION.md) | 固定样例五字段全对 24/24，高风险漏保护 0/12 | 样例参与修复，不能估计真实泛化能力 |
| CloudFallbackTest | 两接口各注入 3 种故障，再次正常请求均恢复 | MockMvc，测试专用网关，不提供线上故障开关 |
| 回环 HTTP | 关闭 Mock 后 DEGRADED，两接口均 503。进程退出后连接失败。重启 Mock 后 UP，编译需确认，429 后分类仍保护 OTP | 两次独立进程，未模拟手机断网及会话续期 |

发现并修正了两个风险。非法输出在服务层拒绝前可能进入缓存，现已在写入前校验。模型异常文本可能包含原始输入，首次注入时六组中四组回显测试标记，修正后只使用稳定错误文案。限流的 Retry-After 和请求 ID 仍可用于排查。

### 端云对照与当日联调安排

| 信号 | 服务端 | 端侧复核要点 |
| --- | --- | --- |
| 超时 | 504 MODEL_TIMEOUT | 保留编译输入，禁止自动保存。分类失败时继续本地裁决 |
| 输出非法 | 502 MODEL_OUTPUT_INVALID | 不使用残缺草案，提示重新生成 |
| 模型不可用或熔断 | 503 SERVICE_UNAVAILABLE | 已确认规则继续生效，无匹配默认保护 |
| 限流 | 429 RATE_LIMITED | 按 Retry-After 等待，不循环重试 |
| 无 HTTP 响应 | 无服务端错误码 | #80 的 NETWORK_UNREACHABLE 只作客户端兜底，取消继续抛出 |

B 的 #80 5abdf154 仅接通 simulateIncoming 与 MockCloudGateway。C 的 #73 4b1992a 已有超时、限流和非法输出提示。两者均经代码及 CI 复核，未证明 Android 已访问本 Jar。#79 66ce69b 尚待 A 同步主线。整合后请 A 触发监听与重复通知，B 验证同键去重、本地优先及跨午夜规则，C 录制输入保留和失败提示，D 比对请求 ID、失败码与恢复结果。记录设备、提交、复现步骤及日志后再冻结。

## 录屏与答辩提纲

1. 先展示版本和 24 条合成样例，说明验证码混入促销标题时仍应保护。
2. 运行不可用模式，展示两条 503 与停服后连接失败的区别。恢复后展示 429 与独立分类仍成功。
3. 展示端侧确认门与本地回退测试，明确标注 Mock。评委若问云端能否直接静音，说明云端只给建议，最终裁决由本地规则与 RiskGuard 执行。

尚缺系统监听整合录像、实际设备断网恢复和真实模型证据。不得据此宣称真机适配或正式上线。

## 12 月 23 日历史复验（服务端 95526fb，D-W2-02/03、D-W3-02/03）

模型、提示词和 Schema 保持上述版本。新增两个独立回归用例，未计入 24 条固定评测集。修复前两项均失败。

- 客户端将卡号替换成 `[BANK_CARD]`。先前“限时优惠”标题会使分类落到 PROMOTION。现在金融占位符优先于促销和物流，返回 FINANCE_PROTECTED、CRITICAL、PROTECT。
- 即使类别为 PROMOTION，风险为 HIGH / CRITICAL 或置信度为 LOW 的非保护建议也要拒绝。返回 502 MODEL_OUTPUT_INVALID，不写入成功缓存。两个接口的六组故障都验证了固定错误文案。

本轮 Windows 回归，服务端 95/95。临时工作树叠加 main 1ad77483 与 #24 2228a75 后 118/118。两次均无跳过。按上文复现不可用和正常模式，均通过，包括 503、429、独立分类保护和停服探测。IF-07 在 [OpenAPI](../contracts/openapi/intent-api.yaml) 中补列已有的 429/502/503/504 响应和 Retry-After。未增删字段和错误码。

### 和客户端一起复验

在 #80 9301ded1 工作树，用 Kotlin 2.1.20 和 JUnit 4 单独编译纯 Kotlin 模块，提取内存仓储、CustomEntry、确认页摘要和错误提示函数，运行应用接线、决策、脱敏和文案测试，共 78 项通过。另用临时 JVM HTTP 适配器连接上述临时工作树的 local-demo Jar，后端监听 127.0.0.1 随机端口。以下均为合成数据，未改 Android 应用装配。

1. 编译“促销请提醒我”，拿到待确认草案。确认门拒绝、模拟仓储写失败都没有新增自定义项。修改为 DEFER 后重试，回调时能查到同 ID 的规则。下一条促销通知优先命中该规则。
2. 关闭云端时网关调用为 0。启用后，客户端脱敏的卡号占位符触发金融保护。“验证码通知请重点提醒我”得到 ALERT。
3. 两个桶各设容量 2，每秒补 0.01。第三次编译收到 429 和正数 Retry-After，客户端映射到等待提示。分类限流且无本地规则时默认保护。
4. 关闭 Mock 并重建临时账号，503 可重试。停止该进程后再请求，没有 HTTP 响应。两种失败下本地规则均有效，无匹配时保护。恢复新进程后再次编译成功。

验证等级为本机 HTTP + JVM、H2、Mock / FAKE_ONLY。此处使用临时测试适配器，未覆盖客户端正式网络实现、Room 与页面联动、#79 监听、设备断网恢复或整合录屏。当天 #79 `66ce69b` 对 main `1ad77483` 的冲突涉及 android-ci.yml、AccountStores.kt、MainActivity.kt、MainViewModel.kt。此冲突已在后续整合中处理，最新状态见文首。
