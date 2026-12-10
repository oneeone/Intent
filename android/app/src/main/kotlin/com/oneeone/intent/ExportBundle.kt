package com.oneeone.intent

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.oneeone.intent.data.NotificationRecord
import com.oneeone.intent.model.Rule
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 隐私设置页的导出：把本机的规则、判断记录和纠错记录打成一份 JSON，交给系统分享。
 *
 * 只写应用缓存目录，不落公共存储；用户选中某个应用发出去后，文件随缓存清理一起消失。
 */
object ExportBundle {

    fun json(
        rules: List<Rule>,
        records: List<NotificationRecord>,
        corrections: List<CorrectionEvent>,
        cloudAiEnabled: Boolean,
        retentionDays: Int,
        exportedAt: Long = System.currentTimeMillis(),
    ): String {
        val root = JSONObject()
        root.put("app", "Intent")
        root.put("exportedAtEpochMillis", exportedAt)
        root.put("cloudAiEnabled", cloudAiEnabled)
        root.put("retentionDays", retentionDays)
        root.put("ruleCount", rules.size)
        root.put("recordCount", records.size)
        root.put("correctionCount", corrections.size)
        root.put("rules", JSONArray(LocalStore.encodeRules(rules)))
        root.put("records", JSONArray(LocalStore.encodeRecords(records)))
        root.put("corrections", JSONArray(LocalStore.encodeCorrections(corrections)))
        return root.toString(2)
    }

    fun write(context: Context, json: String): File {
        val dir = File(context.cacheDir, "export").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
        val file = File(dir, "intent-export-$stamp.json")
        file.writeText(json)
        return file
    }

    /** 拉起系统分享；同一次导出只发这一个文件，避免用户误发整包数据。 */
    fun share(context: Context, file: File) {
        val uri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull() ?: return
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Intent 数据导出")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(
                Intent.createChooser(send, "导出 Intent 数据").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}
