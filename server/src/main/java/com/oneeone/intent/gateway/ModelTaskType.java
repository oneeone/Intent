package com.oneeone.intent.gateway;

/**
 * 模型任务类型。每种任务使用独立的提示模板、输出 Schema、超时预算与降级策略。
 * 业务层只面向任务类型编程，不感知具体模型供应商。
 */
public enum ModelTaskType {
    /** 自然语言规则编译：输入为用户表达，输出为待确认的 RuleDraft。 */
    RULE_COMPILATION,
    /** 疑难通知分类：输入为端侧脱敏后的通知字段，输出为受约束的分类候选。 */
    NOTIFICATION_CLASSIFICATION
}
