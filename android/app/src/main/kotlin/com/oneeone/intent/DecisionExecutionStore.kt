package com.oneeone.intent

import android.content.SharedPreferences
import com.oneeone.intent.data.NotificationRecord
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.system.DecisionExecutionResult
import com.oneeone.intent.system.DecisionExecutionStatus
import org.json.JSONObject

internal class DecisionExecutionStore(private val prefs: SharedPreferences, accountId: String) {
    private val storageKey = "store_${accountId}_decision_executions"

    fun read(): Map<String, DecisionExecutionResult> {
        val stored = runCatching { JSONObject(prefs.getString(storageKey, "{}") ?: "{}") }
            .getOrElse { return emptyMap() }
        return buildMap {
            for (key in stored.keys()) {
                val result = runCatching {
                    val entry = stored.getJSONObject(key)
                    DecisionExecutionResult(
                        eventId = entry.getString("eventId"),
                        action = DecisionAction.valueOf(entry.getString("action")),
                        source = DecisionSource.valueOf(entry.getString("source")),
                        status = DecisionExecutionStatus.valueOf(entry.getString("status")),
                        finishedAtEpochMillis = entry.getLong("finishedAtEpochMillis"),
                        reason = entry.optString("reason").ifEmpty { null },
                    )
                }.getOrNull()
                if (result != null) put(key, result)
            }
        }
    }

    fun write(results: Map<String, DecisionExecutionResult>) {
        val stored = JSONObject()
        for ((key, result) in results) {
            stored.put(key, JSONObject()
                .put("eventId", result.eventId)
                .put("action", result.action.name)
                .put("source", result.source.name)
                .put("status", result.status.name)
                .put("finishedAtEpochMillis", result.finishedAtEpochMillis)
                .put("reason", result.reason))
        }
        val editor = prefs.edit()
        if (results.isEmpty()) editor.remove(storageKey) else editor.putString(storageKey, stored.toString())
        editor.apply()
    }

    fun retain(records: List<NotificationRecord>): Map<String, DecisionExecutionResult> {
        val existing = read()
        val retained = records.mapNotNull { record ->
            existing.forRecord(record)?.let { record.envelope.notificationKey to it }
        }.toMap()
        if (retained != existing) write(retained)
        return retained
    }
}

internal fun Map<String, DecisionExecutionResult>.forRecord(record: NotificationRecord): DecisionExecutionResult? =
    get(record.envelope.notificationKey)?.takeIf { it.eventId == record.envelope.eventId }
