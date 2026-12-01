# Intent Android

Android 客户端采用 Kotlin、Jetpack Compose 和分层多模块结构。领域模型与最终裁决不依赖 Android Framework，系统能力通过接口接入，因此没有真机时仍可使用 Fake 完成主流程开发。

## 模块

| 模块 | 职责 |
|---|---|
| `app` | 应用入口、导航和依赖装配 |
| `core:model` | 共享领域对象与稳定枚举 |
| `core:rule` | 本地规则匹配、冲突处理和决策结果 |
| `core:safety` | 高风险、低置信度和字段不足保护 |
| `core:notification` | Android 通知映射、监听入口与 Fake 通知源 |
| `core:system` | 权限、预静音、代理提醒和健康状态抽象 |
| `core:data` | Repository、Room 骨架和内存替身 |
| `core:network` | 端云接口、脱敏器和 Mock 网关 |
| `feature:onboarding` | 首次使用与能力说明 |
| `feature:health` | 权限和系统健康状态 |
| `feature:rules` | 规则列表与创建入口 |
| `feature:inbox` | 通知收纳箱与解释入口 |

## 环境

- Android Studio 最新稳定版
- JDK 17
- Android SDK 35
- 最低系统 Android 10（API 29）

## 构建

```bash
./gradlew :core:model:test :core:rule:test :core:safety:test testDebugUnitTest lintDebug assembleDebug
```

模拟器默认展示 Fake 数据。真实系统能力接入完成前，不要移除页面中的验证等级提示。
