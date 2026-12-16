# DecisionResult 原因码清单

`reasonCode` 在 schema 里是自由字符串（1..80 字符），不作枚举，因为早期需要边加边用。这份文档是事实上的取值清单，新增原因码请在此登记，端上按前缀做文案映射。

## 本地规则命中（source = LOCAL_RULE）

| 原因码 | 含义 |
|---|---|
| `LOCAL_RULE_MATCHED` | 普通规则命中，无时间窗、无例外 |
| `LOCAL_RULE_TIME_WINDOW` | 命中带时间窗的规则。时间窗与例外同时存在时归到这里 |
| `LOCAL_RULE_WITH_EXCEPTIONS` | 命中带例外条件的规则，当前不在例外范围内 |

## 本地规则未命中（source = DEFAULT_POLICY）

| 原因码 | 含义 |
|---|---|
| `NO_RULE_PROTECTED` | 没有任何启用规则匹配，按默认策略保护 |

## 安全策略强制（source = SAFETY_POLICY）

由 `RiskGuard` 给出，压过规则引擎的输出。

| 原因码 | 含义 |
|---|---|
| `FIELDS_MISSING_PROTECTED` | 标题与正文都为空，无法判断 |
| `OTP_PROTECTED` | 验证码类通知 |
| `FINANCE_PROTECTED` | 金融类通知或含银行卡、金额信号 |
| `LOW_CONFIDENCE_PROTECTED` | 置信度低且不是保护动作 |
| `HIGH_RISK_PROTECTED` | 风险等级高及以上且不是保护动作 |

## 云端建议（source = CLOUD_SUGGESTION）

服务端 `classify` 接口返回，端上不直接采纳，必须过 `RiskGuard` 与本地规则。

| 原因码 | 含义 |
|---|---|
| `OTP_PROTECTED` | 验证码类，建议 PROTECT |
| `FINANCE_PROTECTED` | 金融类，建议 PROTECT |
| `HUMAN_MESSAGE` | 人机对话类，建议 ALERT |
| `LOGISTICS` | 物流类，建议 ARCHIVE |
| `PROMOTION` | 促销类，建议 ARCHIVE |
| `UNKNOWN_PROTECTED` | 分类不出，按保护处理 |

以上六项是服务端 `classify` 的取值白名单，`ModelOutputValidator` 按此校验。`OTP_PROTECTED` 与 `FINANCE_PROTECTED` 和「安全策略强制」一节同名：云端建议沿用同一组码，本地 `RiskGuard` 兜底时产出同样的值，端上按码映射文案不需要两套表。

原表中的 `FINANCE` 不再作为云端建议原因码返回，客户端已有的 `FINANCE` 文案映射可保留作存量兜底，新代码不要再产生这个值。

## 变更规则

新增原因码属于「增加」而非「改语义」，按契约冻结规则允许追加。但端上的文案映射表需要同步，否则会显示原文。改动已有序号含义需要走变更说明。
