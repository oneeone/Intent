# RUN-B-03 账号数据盘点与隔离边界（B 侧审计工作稿）

> 基线：`main 9596cba`。这是代码静态盘点，不等同真机/双账号验收，也未实现真实后端身份映射。资料来自 `AccountStores.kt`、`DecisionExecutionStore.kt`、`MainViewModel.kt` 当前实现，供 C、D 联审。

## 1. 当前身份与存储键

- 当前客户端以 `identity`（本地登录手机号或 `guest`）切换仓储；后端真实账号身份（用户名/密码或未来短信登录）尚未映射到该值。
- 账号数据库：`accountDatabaseName(id)` 生成 `intent_<身份>.db`；guest 固定 `intent_guest.db`。带特殊字符的身份清洗后加哈希，避免碰撞。**新后端 ID 必须映射为稳定、无冲突的本地 accountId，不能直接复用显示名。**
- 共享偏好文件：`intent_user`，`storeKey(field,id) = "store_${id}_${field}"`。

## 2. 已按账号隔离

| 数据 | 位置 | 现状/风险 |
| --- | --- | --- |
| 规则、快照、通知记录 | 每账号独立 Room `intent_<id>.db` | 文件级隔离；包含通知标题/正文，属敏感本地数据 |
| 执行结果 | SharedPreferences `store_<id>_decision_executions` | 按账号+notificationKey，恢复校验 eventId；含动作/状态/原因 |
| 完成态、纠错 | `store_<id>_completed`、`store_<id>_corrections` | 随 id 分格保存 |
| 摘要计划/待补 | `store_<id>_digest_due_date`、`store_<id>_digest_pending_dates` | 按账号；关闭摘要的取消语义仍待 A 明确 |
| 昵称、头像编号/文件 | `store_<id>_nickname/avatar/avatar_path` | 值按账号分格，但头像文件落盘目录是共享 `filesDir`，文件名需防跨账号覆盖或被旧路径引用 |
| 播种/清空状态 | `store_<id>_seeded`、`store_<id>_cleared` | 决定是否种默认数据；真实新账号默认空态的语义需与演示入口分离 |

## 3. 目前仍是全局或活动账号镜像，必须逐项决策

| 数据/选项 | 当前键或位置 | 风险/建议 |
| --- | --- | --- |
| 当前身份指针 | `identity`、`phone`、`nickname`、`avatar`、`avatar_path` | UI 当前活动态镜像，有意共享但必须由真实会话原子驱动；退出/过期后要恢复明确本地状态，不能残留上一用户显示 |
| 云 AI 开关、保留周期 | `cloud_ai`、`retention_days` | 涉及隐私和删除策略，需定义账号级还是设备级；切号不能沿用上人的授权/保留承诺 |
| 低干扰、夜间安静、摘要开关、提醒时间、偏好语气 | `low_disturb`、`night_quiet`、`daily_digest`、`remember_time`、`preference_tone` | 当前设备全局；若作为用户设置需迁入账号范围，否则产品必须明示“只对本机” |
| 自定义项 | `custom_entries` | **高风险**：当前不是按账号 key；真实账号切换可能串自定义规则入口，建议纳入账号命名空间并迁移游客数据 |
| 纠错/模型反馈 | `ai_corrections`、`corrected_ids` | 当前全局 Set；可能泄露一账号对通知的判断给另一账号，需账号化或清除 |
| 主题/强调色/引导 | `onboarded`、`theme_dark`、`accent_argb`、`accent_history` | 可合理设备级，但需在隐私/账号说明中明确不属于同步数据 |
| 缓存大小占位 | `cache_mb` | 非业务真实统计，不应作为清理或验收证据；如保留归设备 UI |

## 4. 真实接入前必须补齐

1. D 给出稳定后端身份字段（建议不可变 subject/userId，不用手机号明文当主键）、注册/登录/刷新/过期/退出契约和短信真实状态。
2. B/C 约定 `backendUserId ↔ localAccountId` 映射及持久位置；会话里不放密码/验证码。会话仅内存时，进程重启后的恢复策略必须明确。
3. 新真实账号默认空规则/空通知/空自定义项；不要自动播 `seedRules`/演示通知，演示数据只由明确入口创建。
4. 游客升级/绑定真实账号：明确是迁移、合并还是保留独立；迁移规则、通知、执行结果、自定义项、纠错并保留原子性与回滚，不做静默清库。
5. 两账号回归：A 登录创建数据→退出→B 登录看到空态→B 创建不同数据→切回 A 数据完整；覆盖 Room、执行结果、自定义项、纠错、账号设置、头像文件、进程重启和会话过期。
6. 清空/过期/恢复演示/导出：按账号限定；完整导出含正文/标识仅给用户本人，不得进入日志、上传或残留测试夹具。

## 5. 交接产物与状态

- 给 C：本清单及账号切换/退出/恢复接口边界；需确认 `custom_entries`、`ai_corrections`、设置项与头像文件策略。
- 给 D：所需稳定身份与错误码；真实注册登录闭环后才可做真实双账号验收。
- 当前仅完成静态盘点，不修改代码、不声称 RUN-B-03 通过。待 D 身份口径与 C 页面会话方案确认后，再在 B 负责的仓储/持久化适配层实现迁移与两账号自动化验证。
