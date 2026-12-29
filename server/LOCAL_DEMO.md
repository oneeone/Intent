# D-W3-02 可复现服务

在 server 目录使用 JDK 21 及以上、PowerShell 7 和 Maven Wrapper。首次构建需联网下载依赖，缓存齐全后可加 `-o`。请用空闲的本机环境，不加载外部 Spring 配置或生产凭据。

```powershell
.\mvnw.cmd -Plocal-demo verify
.\check-demo.ps1
.\check-demo.ps1 -Unavailable
```

检查脚本分别启动一个独立的 Java 进程，只监听 127.0.0.1 的临时端口。每轮创建 H2 内存库，注册随机密码的临时账号，以返回的 Bearer 令牌请求两个业务接口，退出时关闭本轮进程。每次启动都会生成新签名密钥，之前的令牌会失效。日志在 target/demo-*.log。普通构建仍只在测试中使用 H2。

如需手工演示，可运行以下命令，结束时按 Ctrl+C。

```powershell
java -jar target/intent-local-demo.jar --spring.profiles.active=local-demo --server.address=127.0.0.1 --server.port=8080
Invoke-RestMethod http://127.0.0.1:8080/api/v1/health
```

| 核对项 | 预期结果 |
| --- | --- |
| 正常启动 | UP，mockMode 为 true。规则编译和通知分类均返回 mock / intent-mock-1 / prompt-v1 / 1.0 |
| 重复规则 | 草案要求确认。容量 10，每秒补 2 个令牌。检查脚本临时改为容量 2，每秒补 0.1，第三次请求返回 429 和 Retry-After，分类仍正常 |
| 相同任务与输入 | 有效期 60 秒，最多 256 条，满时清过期再按 LRU 淘汰。缓存前校验输出，读写隔离可变 JSON。分类键包含事件 ID |
| 耗时和异常 | 单次预算 1500 毫秒。业务日志仅标识操作、状态和时间，按请求 ID 关联。调用方只传不含用户信息的随机 ID，禁止把正文、手机号、令牌放进请求头作为标识 |
| 关闭 Mock | 本地无可用供应商，健康状态 DEGRADED，两接口均返回可重试的 503，响应没有成功数据 |

2026-12-22 本机验证使用 Windows、JDK 27、Java 21 编译目标，87 项测试通过，两种模式的回环 HTTP 检查通过。只使用合成数据。未验证外网部署、正式数据库、真实模型、模拟器或真机。此 Jar 仅供本机演示，不能作为生产包。
