# 本机模型联调（D-W2-01 补充）

演示仍按 [LOCAL_DEMO.md](LOCAL_DEMO.md) 使用 Mock。以下接入只供开发者单独验证，不改演示参数。仅用合成、已脱敏的输入，勿使用手机真实通知。服务端不会安装或下载模型。

## 启动条件

准备一个可信、仅本机使用的 JSON 对话服务。该服务应在 IPv4 回环端口接收 POST /v1/chat/completions，接受 model、messages、stream=false、response_format.type=json_object、temperature 和 max_tokens，并把 JSON 字符串放入 choices[0].message.content。当前无密钥转发、无代理、无重定向，不支持流式、需要鉴权或返回 Markdown 代码块的模型。请先确认模型服务自身不向外转发数据。

从 server 目录用 JDK 21 以上构建。PowerShell 示例中端口 11434 和模型名 example-model 仅为占位值，请换成已加载模型的实际配置。模型端口须与应用服务分开。

```powershell
.\mvnw.cmd -Plocal-demo verify
java -jar target/intent-local-demo.jar --spring.profiles.active=local-demo --server.port=8080 --intent.mock-mode=false --intent.model.local.enabled=true --intent.model.local.port=11434 --intent.model.local.id=example-model
```

Mock 开启时始终选 Mock。仅关闭 Mock 时两条业务路由均降级到 503。显式启用本机服务后，端口或模型名无效会阻止启动。模型名由配置提供，不证明推理权重版本。停止并按演示说明重启即可恢复原有演示配置。

## 验收方法

1. 首次成功推理前健康状态为 DEGRADED。按 check-demo.ps1 的注册步骤获取临时令牌，再用 Bearer 请求两个接口。令牌只发给应用服务。不要将令牌或原文写入日志。
2. POST /api/v1/rules/compile 的合成输入可用 `{"text":"促销请收纳","locale":"zh-CN"}`。检查草案要求确认、有匹配条件，且 modelProfile 含 local、配置模型名、local-json-v1 和 1.0。禁止自动保存。
3. POST /api/v1/notifications/classify 的输入可用 `{"eventId":"evt-1","packageName":"example.demo","title":"优惠","content":"[OTP]"}`。模型只接收标题和正文。OTP 应得到保护，若模型误报普通分类则拒绝结果。客户端继续本地裁决。
4. 停止模型服务并更换输入以避开缓存。连接失败或上游非 200 返回 503，超时返回 504，非法输出返回 502。重启后在熔断冷却结束时用新输入复测。健康状态反映最近一次实际模型调用和熔断状态，缓存命中不检测模型存活。默认预算 1500 ms，超时后下游可能仍在运行。
5. 记录服务提交、模型文件及版本、启动参数、错误码、请求 ID、响应时间与高风险漏判。真实模型须另跑评测，不能沿用 Mock 的 24 条结果。

## 12 月 23 日验证

113 项 Maven 测试通过，含 LocalModelGatewayTest 18 项。两种原演示模式的回环检查通过。用独立临时 HTTP 模型替身与实际 Spring Boot Jar 复验，首次调用前 DEGRADED，编译成功后 UP，非法输出返回 502 且变为 DEGRADED，随后 OTP 保护成功并恢复 UP。未加载真实模型权重，无真实模型准确率、手机或生产环境结论。
