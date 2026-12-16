package com.oneeone.intent

import com.oneeone.intent.data.NotificationRecord
import com.oneeone.intent.feature.inbox.CorrectionReason
import com.oneeone.intent.model.ConfidenceLevel
import com.oneeone.intent.model.DayOfWeek
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionResult
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.RiskLevel
import com.oneeone.intent.model.Rule
import com.oneeone.intent.model.RuleExceptions
import com.oneeone.intent.model.SensitiveSignal
import com.oneeone.intent.model.TimeWindow
import org.json.JSONArray
import org.json.JSONObject

/**
 * 本机账号数据的编解码。
 *
 * 记录和规则已经搬进各自的 Room 库，这里只剩两件事：完成状态、纠错记录还要写进
 * SharedPreferences，以及导出整包 JSON 时把记录和规则序列化出来。不接触存储本身，方便单独测试。
 */
object LocalStore {

    // region 通知记录

    fun encodeRecords(records: List<NotificationRecord>): String {
        val array = JSONArray()
        records.forEach { record ->
            val envelope = record.envelope
            val decision = record.decision
            array.put(
                JSONObject().apply {
                    put("eventId", envelope.eventId)
                    put("key", envelope.notificationKey)
                    put("pkg", envelope.packageName)
                    put("channel", envelope.channelId ?: "")
                    put("postedAt", envelope.postedAtEpochMillis)
                    put("title", envelope.title)
                    put("content", envelope.content)
                    put("category", envelope.categoryHint.name)
                    put("signals", JSONArray(envelope.sensitiveSignals.map { it.name }))
                    put("openAction", envelope.hasOpenAction)
                    put("action", decision.action.name)
                    put("source", decision.source.name)
                    put("risk", decision.risk.name)
                    put("confidence", decision.confidence.name)
                    put("reason", decision.reasonCode)
                    put("ruleId", decision.matchedRuleId ?: "")
                    put("decidedAt", decision.decidedAtEpochMillis)
                    put("latency", decision.latencyMillis)
                },
            )
        }
        return array.toString()
    }

    // endregion

    // region 规则

    fun encodeRules(rules: List<Rule>): String {
        val array = JSONArray()
        rules.forEach { rule ->
            array.put(
                JSONObject().apply {
                    put("id", rule.id)
                    put("name", rule.name)
                    put("enabled", rule.enabled)
                    put("categories", JSONArray(rule.categories.map { it.name }))
                    put("keywords", JSONArray(rule.keywords.toList()))
                    put("packages", JSONArray(rule.packageNames.toList()))
                    put("action", rule.action.name)
                    put("priority", rule.priority)
                    put("version", rule.version)
                    rule.timeWindow?.let { put("timeWindow", encodeTimeWindow(it)) }
                    if (!rule.exceptions.isEmpty) put("exceptions", encodeExceptions(rule.exceptions))
                },
            )
        }
        return array.toString()
    }

    private fun encodeTimeWindow(window: TimeWindow): JSONObject = JSONObject().apply {
        put("start", window.startMinute)
        put("end", window.endMinute)
        put("days", JSONArray(window.days.map { it.name }))
    }

    private fun encodeExceptions(exceptions: RuleExceptions): JSONObject = JSONObject().apply {
        put("packages", JSONArray(exceptions.packageNames.toList()))
        put("keywords", JSONArray(exceptions.keywords.toList()))
        put("categories", JSONArray(exceptions.categories.map { it.name }))
        put("titles", JSONArray(exceptions.titleKeywords.toList()))
    }

    // endregion

    // region 纠错记录

    /** 纠错记录按 IF-08 的 CorrectionEvent 存，字段名与 schema 保持一致。 */
    fun encodeCorrections(list: List<CorrectionEvent>): String {
        val array = JSONArray()
        list.forEach { event ->
            array.put(
                JSONObject().apply {
                    put("correctionId", event.correctionId)
                    put("eventId", event.eventId)
                    put("correctedAtEpochMillis", event.correctedAtEpochMillis)
                    put("fromAction", event.fromAction.name)
                    put("toAction", event.toAction.name)
                    put("reason", event.reason.name)
                    event.reasonNote?.let { put("reasonNote", it) }
                    event.source?.let { put("source", it.name) }
                    event.matchedRuleId?.let { put("matchedRuleId", it) }
                    event.categoryHint?.let { put("categoryHint", it.name) }
                    put("sensitiveSignals", JSONArray(event.sensitiveSignals.map { it.name }))
                    event.appVersionName?.let { put("appVersionName", it) }
                    event.ruleDraftVersion?.let { put("ruleDraftVersion", it) }
                },
            )
        }
        return array.toString()
    }

    fun decodeCorrections(raw: String?): List<CorrectionEvent> = runCatching {
        if (raw.isNullOrBlank()) return emptyList()
        val array = JSONArray(raw)
        (0 until array.length()).mapNotNull { index -> decodeCorrection(array.optJSONObject(index)) }
    }.getOrDefault(emptyList())

    private fun decodeCorrection(item: JSONObject?): CorrectionEvent? {
        if (item == null) return null
        val id = item.optString("correctionId").takeIf { it.isNotBlank() } ?: return null
        val from = enumOf<DecisionAction>(item.optString("fromAction")) ?: return null
        val to = enumOf<DecisionAction>(item.optString("toAction")) ?: return null
        val reason = enumOf<CorrectionReason>(item.optString("reason")) ?: CorrectionReason.OTHER
        return CorrectionEvent(
            correctionId = id,
            eventId = item.optString("eventId"),
            correctedAtEpochMillis = item.optLong("correctedAtEpochMillis", 0L),
            fromAction = from,
            toAction = to,
            reason = reason,
            reasonNote = item.optString("reasonNote").ifBlank { null },
            source = enumOf<DecisionSource>(item.optString("source")),
            matchedRuleId = item.optString("matchedRuleId").ifBlank { null },
            categoryHint = enumOf<NotificationCategory>(item.optString("categoryHint")),
            sensitiveSignals = stringArray(item.optJSONArray("sensitiveSignals"))
                .mapNotNull { enumOf<SensitiveSignal>(it) }
                .toSet(),
            appVersionName = item.optString("appVersionName").ifBlank { null },
            ruleDraftVersion = item.optInt("ruleDraftVersion", 0).takeIf { it > 0 },
        )
    }

    // endregion

    // region 已处理状态

    fun encodeCompleted(completed: Map<String, Long>): String {
        val obj = JSONObject()
        completed.forEach { (key, time) -> obj.put(key, time) }
        return obj.toString()
    }

    fun decodeCompleted(raw: String?): Map<String, Long> = runCatching {
        if (raw.isNullOrBlank()) return emptyMap()
        val obj = JSONObject(raw)
        obj.keys().asSequence().associateWith { key -> obj.optLong(key, 0L) }
    }.getOrDefault(emptyMap())

    // endregion

    private inline fun <reified T : Enum<T>> enumOf(name: String): T? = runCatching {
        java.lang.Enum.valueOf(T::class.java, name)
    }.getOrNull()

    private fun stringArray(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return (0 until array.length())
            .map { array.optString(it) }
            .filter { it.isNotBlank() }
    }
}
