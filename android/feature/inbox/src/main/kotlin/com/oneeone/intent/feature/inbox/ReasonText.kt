package com.oneeone.intent.feature.inbox

/**
 * 决策原因码的端上文案。
 *
 * 原因码清单见 contracts/schemas/reason-codes.md；该文档说明 reasonCode 是自由字符串、
 * 按前缀做文案映射，故此处对未登记的码给出通用说明，不把英文码直接展示给用户。
 * 新增原因码时只补这里，不改数据层。
 */

/** 详情页用的完整说明。 */
fun reasonSentence(code: String): String = when {
    code.startsWith("MANUAL:") -> "在收纳箱里手动标注的分类，未经过规则判断"
    code == "LOCAL_RULE_TIME_WINDOW" -> "命中带时间窗的规则，当前处于生效时段"
    code == "LOCAL_RULE_WITH_EXCEPTIONS" -> "命中带例外条件的规则，本条不在例外范围内"
    code == "LOCAL_RULE_MATCHED" -> "命中启用的规则，按该规则的处理方式执行"
    code == "NO_RULE_PROTECTED" || code == "NO_RULE_MATCHED" -> "没有任何启用规则匹配，按默认策略保护"
    code == "FIELDS_MISSING_PROTECTED" -> "标题与正文均为空，无法判断，按保护处理"
    code == "OTP_PROTECTED" -> "含验证码特征，安全策略强制保护"
    code == "FINANCE_PROTECTED" -> "含金融或金额特征，安全策略强制保护"
    code == "LOW_CONFIDENCE_PROTECTED" || code == "LOW_CONFIDENCE" -> "判断置信度偏低，安全策略按保护处理"
    code == "HIGH_RISK_PROTECTED" || code == "HIGH_RISK" -> "风险等级较高，安全策略强制保护"
    code == "HUMAN_MESSAGE" -> "识别为人机对话类通知，按提醒处理"
    code == "FINANCE" -> "识别为金融类通知"
    code == "LOGISTICS" -> "识别为物流类通知，按收纳处理"
    code == "PROMOTION" -> "识别为促销类通知，按收纳处理"
    code == "UNKNOWN_PROTECTED" -> "分类未能确定，按保护处理"
    code == "SAFETY_GUARD" -> "安全兜底介入，按保护处理"
    code == "MANUAL_ADD" -> "在收纳箱里手动添加的记录"
    else -> "按默认策略处理"
}

/** 列表用的短标签；没有合适映射时返回 null，调用方不展示。 */
fun reasonTag(code: String): String? = when {
    code.startsWith("MANUAL:") -> "手动标注"
    code == "LOCAL_RULE_TIME_WINDOW" -> "时间窗内"
    code == "LOCAL_RULE_WITH_EXCEPTIONS" || code == "LOCAL_RULE_MATCHED" -> "规则命中"
    code == "NO_RULE_PROTECTED" || code == "NO_RULE_MATCHED" -> "默认保护"
    code == "FIELDS_MISSING_PROTECTED" -> "内容为空"
    code == "OTP_PROTECTED" -> "验证码保护"
    code == "FINANCE_PROTECTED" -> "金融保护"
    code == "LOW_CONFIDENCE_PROTECTED" || code == "LOW_CONFIDENCE" -> "低置信度"
    code == "HIGH_RISK_PROTECTED" || code == "HIGH_RISK" -> "高风险保护"
    code == "HUMAN_MESSAGE" -> "人机对话"
    code == "FINANCE" -> "金融类"
    code == "LOGISTICS" -> "物流类"
    code == "PROMOTION" -> "促销类"
    code == "UNKNOWN_PROTECTED" -> "分类失败"
    code == "SAFETY_GUARD" -> "安全兜底"
    code == "MANUAL_ADD" -> "手动添加"
    else -> null
}
