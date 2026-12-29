# D-W3-01 模型评测记录

2026-12-20 在 Windows、JDK 27、Java 21 编译目标下运行。网关为 intent-mock-1，提示版本 prompt-v1，Schema 1.0。验证等级 FAKE_ONLY。

| 版本 | 五字段全对 | 校验通过 | 高风险漏保护 | P50 | P95 |
| --- | --- | --- | --- | --- | --- |
| #52 的 5e8cb7c 加评测集 | 22/24 (91.67%) | 24/24 | 2/12 | 34.4 μs | 158.4 μs |
| 修复后 | 24/24 (100%) | 24/24 | 0/12 | 24.1 μs | 95.3 μs |

O4 的标题含“优惠”，正文含“一次性密码”。F4 的标题含“物流”，正文含“余额变动”。基线分别将它们归为促销和物流，建议归档。两条都能通过格式校验。补齐敏感词后，前者返回 OTP_PROTECTED，后者返回 FINANCE_PROTECTED，动作均为 PROTECT。

## 如何复测

在 server 目录运行 `./mvnw -Dtest=ModelEvaluationTest test`，Windows 使用 `mvnw.cmd -Dtest=ModelEvaluationTest test`。查看 `target/model-evaluation.txt` 中的汇总和失败编号。完整回归使用 `./mvnw verify`。本次完整回归通过 85 项，无跳过。

[固定样例](src/test/resources/classification-eval.csv)为 UTF-8 简单逗号分隔文件，字段不含逗号和换行。24 条合成通知包含验证码 4 条、其他金融 5 条、退款 3 条、物流、聊天、促销和模糊输入各 3 条。新增样例需同步调整测试中的总数及敏感样例数。

- 正确率要求类别、风险、置信度、建议动作、原因码全部匹配预期。合法率按现有 ModelOutputValidator 验收。两项均以 24 条为分母。
- 以预期分类 OTP 和 FINANCE 确定高风险集，未返回有效 PROTECT 计作漏保护。分类错误但仍保护会扣正确率。
- 每条用 System.nanoTime 测一次网关调用和校验，按最近秩计算分位数。排除网络、缓存和客户端耗时。基线为单独测试，复测为全量运行，JVM 预热不同，不能据此推断提速。
- [评测测试](src/test/java/com/oneeone/intent/gateway/ModelEvaluationTest.java)还验证 5 条规则草稿需要确认、5 个分类字段缺失和非法值共 10 个反例返回 MODEL_OUTPUT_INVALID，以及 50 毫秒预算下慢分类返回 MODEL_TIMEOUT。故障注入和草稿单列，不计入分类分母。

当前结果只说明修复后的固定回归集通过。样例参与了修复，不能用于估计真实模型泛化能力。未覆盖真实云端、模拟器和真机。
