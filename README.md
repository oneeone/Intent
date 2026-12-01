# Intent

Intent 是一个面向 Android 的通知治理项目。它通过用户授权获取通知监听和免打扰策略能力，在设备本地完成安全优先的规则裁决，并用代理提醒、静默收纳和可解释记录降低无效通知干扰。

当前仓库是竞赛版 MVP 的工程底座，重点保证四名成员可以围绕冻结契约并行开发。项目默认没有真机，所有系统能力都提供 Fake 或 Mock 实现；涉及厂商 ROM、预静音和代理提醒的结论，必须等后续获得设备后再验证。

## 仓库结构

```text
Intent/
├─ android/        Android 多模块客户端
├─ server/         Spring Boot 后端与确定性 Mock AI 接口
├─ contracts/      OpenAPI、JSON Schema 和联调样例
├─ docs/           架构决策、团队边界与开发说明
├─ scripts/        一键检查脚本
└─ .github/        持续集成与协作模板
```

## 设计基线

- 本地最终裁决：云端不能直接控制设备动作。
- 安全优先：字段不足、低置信度或高风险时默认保护通知。
- 离线可用：云端故障不能阻塞本地规则、保护与记录。
- 契约先行：`NotificationEnvelope`、`Rule`、`DecisionResult` 等共享对象先冻结再并行实现。
- 能力诚实：无真机阶段使用 Fake，禁止把模拟器结果写成厂商兼容结论。

## 快速开始

### 后端

需要 JDK 21 或以上版本。

```bash
cd server
./mvnw spring-boot:run
```

服务启动后可访问：

- `GET http://localhost:8080/api/v1/health`
- `POST http://localhost:8080/api/v1/rules/compile`
- `POST http://localhost:8080/api/v1/notifications/classify`

### Android

推荐使用 Android Studio 导入 `android` 目录，使用 JDK 17、Android SDK 35 和模拟器运行。命令行检查：

```bash
cd android
./gradlew :core:model:test :core:rule:test :core:safety:test testDebugUnitTest lintDebug assembleDebug
```

本机没有 Android SDK 时，可先开发 `core:model`、`core:rule` 和 `core:safety` 等纯业务代码，由 GitHub Actions 完成完整构建。

### 全仓检查

Windows：

```powershell
./scripts/check.ps1
```

macOS 或 Linux：

```bash
./scripts/check.sh
```

## 开发入口

- 共享接口：`contracts/openapi/intent-api.yaml`
- Android 模块说明：`android/README.md`
- 后端说明：`server/README.md`
- 成员边界：`docs/TEAM.md`
- 无真机开发规则：`docs/NO_DEVICE_DEVELOPMENT.md`
- 架构决策：`docs/adr/`

## 当前阶段

该版本完成工程结构、共享契约、领域模型、基础规则引擎、安全保护、Fake 系统能力、Android 页面骨架、后端 Mock API、自动化测试和 CI。真实通知监听、Room 持久化、厂商适配和模型供应商接入仍需按三周计划逐步实现。
