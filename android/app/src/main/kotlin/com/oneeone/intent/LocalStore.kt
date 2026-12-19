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
import com.oneeone.intent.system.DecisionExecutionResult
import com.oneeone.intent.system.DecisionExecutionStatus
import org.json.JSONArray
import org.json.JSONObject

/**
 * 本地账号数据的编解码。
 *
 * 每个账号（手机号或 guest）各存一套记录、规则和已处理状态，
 * 统一以 JSON 字符串放进 SharedPreferences，这里只负责对象与 JSON 的互转，
 * 不接触存储本身，方便单独测试。
 */
object LocalStore {

    // region 通知记录

    fun encodeRecords(
        records: List<NotificationRecord>,
        executions: Map<String, DecisionExecutionResult> = emptyMap(),
    ): String {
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
                    executions[envelope.notificationKey]?.let { execution ->
                        put("execution", JSONObject().apply {
                            put("status", execution.status.name)
                            put("finishedAt", execution.finishedAtEpochMillis)
                            execution.reason?.let { put("reason", it) }
                        })
                    }
                },
            )
        }
        return array.toString()
    }

    fun decodeRecords(raw: String): List<NotificationRecord> = runCatching {
        val array = JSONArray(raw)
        (0 until array.length()).mapNotNull { index -> decodeRecord(array.optJSONObject(index)) }
    }.getOrDefault(emptyList())

    fun decodeDecisionExecutions(raw: String): Map<String, DecisionExecutionResult> = runCatching {
        val array = JSONArray(raw)
        buildMap {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val execution = item.optJSONObject("execution") ?: continue
                val notificationKey = item.optString("key").takeIf { it.isNotBlank() } ?: continue
                val eventId = item.optString("eventId").takeIf { it.isNotBlank() } ?: continue
                val action = enumOf<DecisionAction>(item.optString("action")) ?: continue
                val source = enumOf<DecisionSource>(item.optString("source")) ?: continue
                val status = enumOf<DecisionExecutionStatus>(execution.optString("status")) ?: continue
                put(notificationKey, DecisionExecutionResult(
                    eventId = eventId,
                    action = action,
                    source = source,
                    status = status,
                    finishedAtEpochMillis = execution.optLong("finishedAt"),
                    reason = execution.optString("reason").ifBlank { null },
                ))
            }
        }
    }.getOrDefault(emptyMap())

    private fun decodeRecord(item: JSONObject?): NotificationRecord? {
        if (item == null) return null
        val key = item.optString("key").takeIf { it.isNotBlank() } ?: return null
        val action = enumOf<DecisionAction>(item.optString("action")) ?: return null
        val envelope = NotificationEnvelope(
            eventId = item.optString("eventId").ifBlank { key },
            notificationKey = key,
            packageName = item.optString("pkg"),
            channelId = item.optString("channel").ifBlank { null },
            postedAtEpochMillis = item.optLong("postedAt", 0L),
            title = item.optString("title"),
            content = item.optString("content"),
            categoryHint = enumOf<NotificationCategory>(item.optString("category"))
                ?: NotificationCategory.UNKNOWN,
            sensitiveSignals = stringArray(item.optJSONArray("signals"))
                .mapNotNull { enumOf<SensitiveSignal>(it) }
                .toSet(),
            hasOpenAction = item.optBoolean("openAction", false),
        )
        val decision = DecisionResult(
            eventId = envelope.eventId,
            action = action,
            source = enumOf<DecisionSource>(item.optString("source")) ?: DecisionSource.DEFAULT_POLICY,
            risk = enumOf<RiskLevel>(item.optString("risk")) ?: RiskLevel.LOW,
            confidence = enumOf<ConfidenceLevel>(item.optString("confidence")) ?: ConfidenceLevel.MEDIUM,
            reasonCode = item.optString("reason"),
            matchedRuleId = item.optString("ruleId").ifBlank { null },
            decidedAtEpochMillis = item.optLong("decidedAt", 0L),
            latencyMillis = item.optLong("latency", 0L),
        )
        return NotificationRecord(envelope, decision)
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

    fun decodeRules(raw: String): List<Rule> = runCatching {
        val array = JSONArray(raw)
        (0 until array.length()).mapNotNull { index -> decodeRule(array.optJSONObject(index)) }
    }.getOrDefault(emptyList())

    private fun decodeRule(item: JSONObject?): Rule? {
        if (item == null) return null
        val id = item.optString("id").takeIf { it.isNotBlank() } ?: return null
        val action = enumOf<DecisionAction>(item.optString("action")) ?: return null
        return runCatching {
            Rule(
                id = id,
                name = item.optString("name").ifBlank { "规则" },
                enabled = item.optBoolean("enabled", true),
                packageNames = stringArray(item.optJSONArray("packages")).toSet(),
                keywords = stringArray(item.optJSONArray("keywords")).toSet(),
                categories = stringArray(item.optJSONArray("categories"))
                    .mapNotNull { enumOf<NotificationCategory>(it) }
                    .toSet(),
                action = action,
                priority = item.optInt("priority", 50).coerceIn(0, 100),
                version = item.optInt("version", 1).coerceAtLeast(1),
                timeWindow = decodeTimeWindow(item.optJSONObject("timeWindow")),
                exceptions = decodeExceptions(item.optJSONObject("exceptions")),
            )
        }.getOrNull()
    }

    private fun encodeTimeWindow(window: TimeWindow): JSONObject = JSONObject().apply {
        put("start", window.startMinute)
        put("end", window.endMinute)
        put("days", JSONArray(window.days.map { it.name }))
    }

    private fun decodeTimeWindow(item: JSONObject?): TimeWindow? {
        if (item == null) return null
        return runCatching {
            TimeWindow(
                startMinute = item.optInt("start", 0).coerceIn(0, 1439),
                endMinute = item.optInt("end", 0).coerceIn(0, 1439),
                days = stringArray(item.optJSONArray("days"))
                    .mapNotNull { enumOf<DayOfWeek>(it) }
                    .toSet(),
            )
        }.getOrNull()
    }

    private fun encodeExceptions(exceptions: RuleExceptions): JSONObject = JSONObject().apply {
        put("packages", JSONArray(exceptions.packageNames.toList()))
        put("keywords", JSONArray(exceptions.keywords.toList()))
        put("categories", JSONArray(exceptions.categories.map { it.name }))
        put("titles", JSONArray(exceptions.titleKeywords.toList()))
    }

    private fun decodeExceptions(item: JSONObject?): RuleExceptions {
        if (item == null) return RuleExceptions()
        return RuleExceptions(
            packageNames = stringArray(item.optJSONArray("packages")).toSet(),
            keywords = stringArray(item.optJSONArray("keywords")).toSet(),
            categories = stringArray(item.optJSONArray("categories"))
                .mapNotNull { enumOf<NotificationCategory>(it) }
                .toSet(),
            titleKeywords = stringArray(item.optJSONArray("titles")).toSet(),
        )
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
