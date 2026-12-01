# ADR 0002 系统能力使用可替换适配器

## 状态

已确认

## 决策

通知监听、免打扰规则、代理提醒、系统音频状态和原页面跳转统一通过接口暴露，领域层不得依赖 Android Framework 对象。

## 原因

团队暂时没有真机，且厂商 ROM 行为存在差异。抽象接口可以让业务和界面使用 Fake 并行开发，后续替换为真实适配器时不改领域语义。

## 影响

没有真实设备证据的实现只能标记为 `FAKE_ONLY` 或 `DEVICE_REQUIRED`。`Notification`、`PendingIntent`、`Context` 等对象不得进入共享领域模型。
