package com.oneeone.intent.feature.inbox

/**
 * 用户纠正一次判断的原因，取值与 contracts/schemas/correction-event.schema.json 的
 * `reason` 枚举一一对应；文案只在这里写，页面和存储都引用这一份。
 */
enum class CorrectionReason(val text: String) {
    WRONG_ACTION("动作选错了"),
    MISSED_IMPORTANT("漏掉了重要的"),
    TOO_NOISY("打扰太多"),
    RULE_MISMATCH("规则命中错了"),
    CLASSIFY_WRONG("分类判错了"),
    OTHER("其他原因"),
}
