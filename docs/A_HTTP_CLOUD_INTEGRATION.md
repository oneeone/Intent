# A 的 HTTP 应用接线与联调

本分支从 main f8f287d 创建，保留提交历史接入 #86 的 5537ef6。默认 debug 和 release 继续使用 MockCloudGateway。httpDebug 是独立联调应用，applicationId 为 com.oneeone.intent.http。它使用实际 HTTP 请求，后端推理仍由 D 的 local-demo 配置决定。

## 应用入口

IntentApplication 持有唯一 AppCloudRuntime。默认 MainViewModel 从 Application 取得网关，页面规则编译与 NotificationListenerService 启动的分类路由共用这份网关。现有测试仍可显式注入 Fake 或 Mock。

httpDebug 的“我的 → 设置 → 连接测试服务”使用后端现有 username/password 注册或登录。联调会话仅保存于内存，账号切换、退出、过期及 401 会清理会话，进程重启后重新连接。该连接不冒充手机号登录，也不改变本地手机号身份和 Room 账号仓储。

httpDebug 的网络安全配置仅对 10.0.2.2、127.0.0.1 和 localhost 允许明文 HTTP。普通 debug 和 release 不带这份配置或连接 Activity。默认地址固定为 http://10.0.2.2:8080。

## 本机使用

需要 Android 模拟器、JDK 21、Android SDK 35。下载、SDK 和缓存优先放 D 盘。没有本机 SDK 时使用 GitHub Actions 的同版构建和测试结果。

1. 在 server 目录执行 ./mvnw -Plocal-demo verify，启动 java -jar target/intent-local-demo.jar --spring.profiles.active=local-demo --server.address=127.0.0.1 --server.port=8080。
2. 在 android 目录执行 ./gradlew :app:assembleHttpDebug。应用 APK 位于 app/build/outputs/apk/httpDebug/app-httpDebug.apk。
3. 安装名为“Intent HTTP 联调”的应用，完成引导，在设置中连接测试服务。首次勾选创建临时账号，后续在同一后端进程使用登录。服务重启会清空 H2 与旧令牌。
4. 在规则页生成草稿，确认前不写入规则。通知分类需在隐私设置主动开启。云分类关闭时通知不会调用分类接口，页面生成草稿仍会请求后端。
5. 授权通知访问和通知发送，手动开启保护，用合成通知验证处理结果。

手机号验证码接口在当前服务中未实现，HTTP 模式显示明确说明。请勿发送真实通知、真实账号或生产令牌。

## 自动验证

Android HTTP Cloud CI 从同一个提交构建应用 APK、测试 APK 和实际 Spring local-demo jar。模拟器运行 API 34 AOSP x86_64。脚本先启动真实服务，再通过标记协调停服、恢复、新签名密钥、503 降级和 429 限流，服务端与 Android 按请求 ID 对账。

联调测试使用 Application 的正式装配与系统通知入口，验证以下结果。

- 云分类关闭时零分类调用。
- HTTP 编译返回必须确认的草稿，确认后落入当前 Room。
- 系统通知经 HTTP 分类，OTP 仍受本地安全保护。
- 停服期间命中本地规则或默认保护，记录和执行结果继续保存。
- 恢复后同键重投不重新分类、不改写首条记录及执行结果，新键继续正常处理。
- 服务重启后旧令牌收到 401 并清除，重新连接后恢复。
- 实际 503 可重试，通知回退到本地。
- 实际 429 读取 Retry-After，并按本地规则或默认策略安全处理。

运行入口为 scripts/verify_android_http_cloud.sh。报告含提交号、三个制品的 SHA-256、断网阶段、请求 ID 对账和测试输出。诊断不保存通知正文或令牌。普通 Android CI 继续验证 Mock 默认路径和既有页面。

## 交接范围

A 提供应用接线、httpDebug 包、系统入口及故障恢复证据。B 复核 HttpCloudGateway、会话桥接、错误元数据与本地安全边界。D 核对当前 Spring 版本、认证与请求 ID。C 用同版包复核设置入口、失败页面及恢复提示。远端通过后保留评审，整合 PR 合入前不将 #86 视为最终验收完成。

当前验收环境为模拟器与本机 H2 服务。真实短信、真实模型、真机声振、厂商 ROM 和长期后台行为另行验证。
