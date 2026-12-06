# C · 第一周交付说明（客户端页面与业务流程）

> 对应《Intent 三周开发分工与协作计划 V1.0》8.3 节 C 成员第一周任务。
> 验证环境：Android AOSP 模拟器 `Intent_API36`（1080×2400，density 3.0），未做真机验证。

---

## 一、第一周任务对照

| 时间 | 计划任务 | 完成情况 | 证据 |
| --- | --- | --- | --- |
| 第 1–2 天 | 搭建导航、页面框架和统一状态模型；主要页面均可进入 | 完成，且已超出：底部 4 个 tab（首页 / 规则 / 收纳箱 / 我的）+ 13 个二级页面；状态由单个 `MainViewModel` 统一持有并落盘 | 全页面截图，冷启动可直达任意页 |
| 第 3–4 天 | 规则列表、收纳箱、通知详情 Fake 页面；Fake 数据可完整展示 | 完成，数据不是硬编码页面，而是走 `Repository` + `RuleEngine` + `RiskGuard` 真实算出 `DecisionResult` | 规则列表、收纳箱（按优先级排序）、详情页（命中规则 / 原因 / 风险） |
| 第 5–7 天 | 新建规则、首次引导、运行状态框架；接 Fake Repository 与 Fake HealthState | 完成：新建规则走「一句话 → RuleDraft → 确认/修改 → 入库」，含分类多选与 0–100 优先级输入；运行状态页接 `FakePlatformCapability.healthState` | 新建规则三步截图、运行状态页截图 |

第一周联合验收要求的「C 可以通过 Fake 或真实 Repository 展示通知和判断结果」已满足：通知进入 → `RuleEngine.decide` → `RiskGuard.apply` → 记录 → 列表与详情展示，全链路在客户端内闭合。

---

## 二、已完成能力

**导航与骨架**

- 底部 4 tab：首页 / 规则 / 收纳箱 / 我的；二级页均带返回键，返回逻辑统一用 `popBackStack()`。
- 启动页：Canvas 画 300° 弧旋转一周，中心衬线 `c` 只做透明度淡入，约 1.1s 后整层淡出、首页淡入；不再出现系统静态开屏图（`Theme.Intent`）。
- 权限引导：不单独插首启页（按产品要求首启直达首页），权限用途与关闭方式放在「隐私协议」页和「运行状态」页，后者同时展示通知访问、监听连接、代理通道的可用性。

**页面清单**

| 路由 | 页面 | 数据来源 |
| --- | --- | --- |
| `home` | 首页：保护开关、状态卡、今日已处理、规则命中统计 | `healthState` + `records` + `todayCompletedCount` |
| `rules` | 规则列表：启停、优先级、命中次数、进入编辑 | `RuleRepository` |
| `rules/create` | 新建规则：一句话描述 → 草稿确认 → 保存 | `CloudGateway.compileRule`（Mock） |
| `rules/edit/{ruleId}` | 规则编辑：名称 / 关键词 / 分类 / 优先级 / 处理方式 | `RuleRepository.save` |
| `inbox` | 收纳箱：按「规则优先级降序 + 时间降序」，左滑标记已完成 | `records` |
| `inbox/detail/{index}` | 通知详情：原文、命中规则、处理原因、风险与置信度、「怕忘？」设闹钟 | `NotificationRecord` |
| `health` | 运行状态：权限、监听、代理通道、限制说明 | `PlatformCapability.healthState` |
| `profile` | 我的：渐变卡、头像、统计（已启用规则 / 今日已处理）、设置入口 | `MainViewModel` |
| `profile/completed` | 今日已处理：今天左滑完成的记录 | `completedRecordsToday` |
| `profile/settings` | 设置：账号、缓存、隐私、纠错、开发者模式、退出登录 | `MainViewModel` |
| `profile/help` | 使用帮助（8 条） | 静态 |
| `profile/feedback` | 意见反馈 | 本地状态 |
| `profile/correction` | 纠错：标记某条判断不对 | `markCorrected` |
| `profile/privacy` | 隐私协议 | 静态 |
| `profile/developer` | 开发者模式：每天几点提醒、消息更倾向、接入 AI（占位） | `rememberTime` / `preferenceTone` |
| `login` | 登录：手机号 + 验证码、隐私同意勾选 | `loginWithPhone` |

**账号与数据隔离**

- 身份 = 手机号或 `guest`，持久化在 `identity` 键。
- 每个身份一套独立存储：`store_<id>_records` / `_rules` / `_completed` / `_nickname` / `_avatar` / `_avatar_path`。
- 冷启动 `bootstrap()` 按 `identity` 装载对应那套数据（本轮修复：guest 身份此前只恢复头像昵称，不恢复记录与规则）。
- 登录 = 先冻结当前身份 → 载入目标身份；退出 = 冻结当前 → 回到 guest。互不可见。

**交互细节**

- 收纳箱左滑（`SwipeToDismissBox`，仅右→左）标记完成，绿色底 + 勾 +「已完成」，写入 `completedAt`。
- 「今日已处理」按自然日统计，首页与我的页共用同一口径。
- 通知详情「怕忘？」真实调用 `AlarmClock.ACTION_SET_ALARM` 起系统闹钟。
- 头像：6 款预设（居中排列、无文字）或从相册选图（`GetContent` → 居中裁正方形 → 存 `files/avatar_<identity>.png`）。
- 登录页隐私同意：左侧圆圈默认勾选，取消勾选后点登录提示「请先勾选同意隐私协议」。

**界面测试**

`app/src/androidTest/.../KeyScreensTest.kt`，4 条 Compose 用例，跑在模拟器上：

| 用例 | 断言 |
| --- | --- |
| `completed_empty_shows_guidance` | 今日已处理空列表显示引导文案 |
| `completed_with_records_shows_done_tag` | 有记录时显示标题、「已完成」与动作标签 |
| `developer_screen_shows_preferences` | 开发者模式显示提醒偏好、消息倾向、接入 AI |
| `login_empty_submit_warns_phone_length` | 登录页空提交提示「手机号需要 11 位」 |

```powershell
gradle -Dorg.gradle.java.installations.paths=$env:JAVA_HOME :app:connectedDebugAndroidTest
```

最近一次结果：`tests=4 failures=0 errors=0`，用时 6.8s。

---

## 三、接口清单

### 3.1 C 依赖的接口（当前实现 / 待替换）

| 接口 | 提供者 | C 的调用点 | 当前实现 | 状态 |
| --- | --- | --- | --- | --- |
| `RuleRepository.observeRules(): Flow<List<Rule>>` `save(rule)` `delete(id)` | B | 规则列表、新建、编辑、启停、删除 | `InMemoryRuleRepository` | 契约一致，等 B 的 Room 版 |
| `NotificationRepository.observeRecords(): Flow<List<NotificationRecord>>` `save(record)` `clear()` | B | 收纳箱、详情、今日已处理 | `InMemoryNotificationRepository` | 同上 |
| `RuleEngine.decide(envelope, rules): DecisionResult` | B | `simulateIncoming` 生成记录时 | 已实现 | 可用 |
| `RiskGuard.apply(envelope, candidate): DecisionResult` | B | 同上，安全兜底 | 已实现 | 可用 |
| `PlatformCapability.healthState: StateFlow<HealthState>` `refreshHealth()` `setProtectionEnabled(Boolean)` | A | 首页状态卡、运行状态页、保护开关 | `FakePlatformCapability` | 等 A 的 AOSP 实现 |
| `CloudGateway.compileRule(text): CloudResult<RuleDraft>` | D | 新建规则「生成」 | `MockCloudGateway` | 等 D 的 OpenAPI |
| `CloudGateway.classify(envelope): CloudResult<CloudClassification>` | D | 预留（暂未接主链路） | Mock | 第二轮接 |
| `NotificationEnvelope` / `Rule` / `DecisionResult` / `RuleDraft` / `HealthState` | A / B | 全页面数据载体 | 已冻结模型 | 只增可选字段 |

### 3.2 C 对外提供的接口（`MainViewModel` 公共 API）

界面层只依赖 `MainViewModel`，不直接碰 Repository。

**状态流（`StateFlow`，UI 用 `collectAsStateWithLifecycle()` 订阅）**

```kotlin
val healthState: StateFlow<HealthState>
val rules: StateFlow<List<Rule>>
val records: StateFlow<List<NotificationRecord>>      // 已过滤完成项，按优先级+时间排序
val completedRecordsToday: StateFlow<List<NotificationRecord>>
val todayCompletedCount: StateFlow<Int>
val draft: StateFlow<RuleDraft?>
val compiling: StateFlow<Boolean>
val message: StateFlow<String?>
val nickname / phone / avatar / avatarImagePath: StateFlow<...>
val dailyDigest / nightQuiet / lowDisturb / rememberTime / preferenceTone: StateFlow<...>
```

**规则与通知**

```kotlin
fun proposeRule(text: String)                 // 自然语言 → 草稿
fun discardDraft()
fun saveDraft(draft: RuleDraft)               // 草稿入库
fun toggleRule(rule: Rule)
fun updateRule(rule: Rule)                    // 编辑保存，version+1
fun deleteRule(id: String)
fun completeRecord(record: NotificationRecord) // 左滑完成
fun simulateIncoming(scenario: FakeNotificationScenario)
fun clearRecords()
```

**运行状态**

```kotlin
fun toggleProtection()
fun refreshHealth()
```

**账号与资料**

```kotlin
fun bootstrap()                    // 冷启动恢复身份数据（MainActivity 内调用一次）
fun loginWithPhone(phoneNumber: String)
fun logout()
fun rename(newName: String)
fun updateAvatar(index: Int)
fun setAvatarFromGallery(uri: Uri)
fun completeOnboarding()
```

**设置项**

```kotlin
fun setDailyDigest(enabled: Boolean)
fun setNightQuiet(enabled: Boolean)
fun setLowDisturb(enabled: Boolean)
fun setRememberTime(value: String)   // "HH:mm"
fun setPreferenceTone(value: String) // important | balanced | all
fun clearCache()
fun markCorrected(eventId: String)
```

### 3.3 本地存储契约（`LocalStore` + SharedPreferences `intent_user`）

`LocalStore` 负责对象 ↔ JSON，纯函数、不读写存储：

```kotlin
object LocalStore {
    fun encodeRecords(records: List<NotificationRecord>): String
    fun decodeRecords(raw: String): List<NotificationRecord>
    fun encodeRules(rules: List<Rule>): String
    fun decodeRules(raw: String): List<Rule>          // 含 timeWindow / exceptions
    fun encodeCompleted(map: Map<String, Long>): String
    fun decodeCompleted(raw: String?): Map<String, Long>
}
```

键位：

| 键 | 类型 | 含义 |
| --- | --- | --- |
| `identity` | String | `guest` 或手机号 |
| `store_<id>_records` | String(JSON) | 该身份的通知记录 |
| `store_<id>_rules` | String(JSON) | 该身份的规则（含时间窗与例外） |
| `store_<id>_completed` | String(JSON) | 通知键 → 完成时间戳 |
| `store_<id>_nickname` / `_avatar` / `_avatar_path` | String / Int / String | 该身份的名字与头像 |
| `protection` `daily_digest` `night_quiet` `low_disturb` `remember_time` `preference_tone` | 各自类型 | 全局设置 |

---

## 四、怎么跑、怎么用

**环境**

- JDK 17：`D:\Android\jdk17\jdk-17.0.21.1+2`
- Gradle 8.13 + `GRADLE_USER_HOME=D:\Android\.gradle`
- Android SDK platform-tools / emulator，AVD `Intent_API36`

**构建与安装**

```powershell
$env:JAVA_HOME='D:\Android\jdk17\jdk-17.0.21.1+2'
$env:GRADLE_USER_HOME='D:\Android\.gradle'
cd android
gradle -Dorg.gradle.java.installations.paths=$env:JAVA_HOME :app:assembleDebug

adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell monkey -p com.oneeone.intent -c android.intent.category.LAUNCHER 1
```

**演示路线（约 3 分钟）**

1. 启动页 c 转一圈 → 首页「保护中 / 关闭保护」。
2. 首页 → 收纳箱：三条样例通知按规则优先级排列（新消息 90 → 包裹 60 → 优惠 40），左滑一条 → 变「已完成」并消失。
3. 回首页：今日已处理 +1；点它进入「今日已处理」列表。
4. 规则页 → 右下「+」→ 输入「促销通知别烦我」→ 生成草稿 → 选分类、填优先级 → 保存 → 列表出现新规则；点卡片可编辑。
5. 我的页 → 点「已启用规则」跳规则页；点头像可换 6 款预设或从相册选图；点登录胶囊用任意 11 位手机号 + ≥4 位验证码登录（不联网校验）。
6. 登录后数据变空（新账号独立一份），再退出登录 → guest 的记录原样回来。
7. 设置 → 开发者模式：设每天几点提醒、选消息倾向。

**账号规则**

- 手机号登录即建号，验证码任意 ≥4 位；不点「获取验证码」也能提交。
- 每个手机号一套数据，互不可见；退出回 guest 自己那份。

**已知限制**

- 模拟器无网络、无中文输入法，中文只能通过界面内已有文案与英文/数字验证。
- 当前为 `FakePlatformCapability`：保护开关只改变 `HealthState`，不做真实通知拦截。
- 登录与云端均为本地 Mock，不发请求、不存密码。

---

## 五、诚实缺口

1. 界面测试目前 4 条，覆盖页面渲染与一处失败提示，尚未覆盖端到端流程（底部导航切换、左滑手势、登录后数据切换）；这些仍靠人工截图验收。
2. 未在真机验证；所有结论限定 AOSP 模拟器。
3. 记录与规则目前落在 SharedPreferences（C 侧自管），等 B 的 Room + `RuleRepository` 就绪后切过去；届时 Room 的 `RuleEntity` 需补 `timeWindow` 与 `exceptions`，否则换库会丢这两个字段（`RuleEngine.matches` 目前也尚未判断时间窗与例外）。
4. 云端配线（`CloudGateway` 真实实现）未接，`classify` 未进主链路。
5. 通知详情路由用列表下标 `index`，若详情打开期间列表变化（如后台新增通知）可能指向相邻记录，第二周改为用 `notificationKey` 定位。

---

## 六、给其他成员的对接请求

- **B**：`RuleRepository` / `NotificationRepository` 两个接口已按 `core/data` 现有签名调用，换成 Room 实现时页面零改动；请给 `RuleEntity` 补 `timeWindow`、`exceptions`，并让 `RuleEngine.matches` 判断时间窗与例外。
- **A**：`HealthScreen` 只依赖 `PlatformCapability.healthState` 与 `refreshHealth()`；真实 `NotificationListenerService` 接上后，首页状态卡与运行状态页自动反映。代理提醒需要 `DecisionResult` → 动作的执行结果回传。
- **D**：`compileRule` 已按 `CloudResult.Success/Failure` 处理，失败码直接展示给用户；接真实接口时只需替换 `MockCloudGateway`，错误码沿用同一套字符串。
