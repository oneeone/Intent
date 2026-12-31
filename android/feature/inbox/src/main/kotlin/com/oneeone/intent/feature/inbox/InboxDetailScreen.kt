package com.oneeone.intent.feature.inbox

import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneeone.intent.data.NotificationRecord
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionSource
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val TextPrimary: Color
    get() = if (com.oneeone.intent.feature.common.PaletteFlags.dark) Color(0xFFEDEFF6) else Color(0xFF161826)
private val TextSecondary: Color
    get() = if (com.oneeone.intent.feature.common.PaletteFlags.dark) Color(0xFF9AA1B4) else Color(0xFF7A8098)
private val DividerSoft: Color
    get() = if (com.oneeone.intent.feature.common.PaletteFlags.dark) Color(0xFF2A2F3C) else Color(0xFFEBEDF5)
private val SurfaceSoft: Color
    get() = if (com.oneeone.intent.feature.common.PaletteFlags.dark) Color(0xFF232733) else Color(0xFFF3F5FA)

/** 卡片底色：夜间换成深灰板。 */
private val CardBg: Color
    get() = if (com.oneeone.intent.feature.common.PaletteFlags.dark) Color(0xFF1B1E28) else Color.White
private val ProtectGreen = Color(0xFF0E9B7E)
private val BrandIndigo: Color
    get() = Color(com.oneeone.intent.feature.common.PaletteFlags.accentArgb)

@Composable
fun InboxDetailScreen(
    record: NotificationRecord?,
    onBack: () -> Unit,
    ruleName: String? = null,
    modifier: Modifier = Modifier,
    /** 这条判断是否已经纠正过，由数据层传入，避免重进页面又变回未纠正。 */
    corrected: Boolean = false,
    ruleId: String? = null,
    onCorrect: (DecisionAction, CorrectionReason, String?) -> Unit = { _, _, _ -> },
    onOpenRuleEdit: (String) -> Unit = {},
    onCreateRule: (String) -> Unit = {},
    proxyAlertStatus: String? = null,
    /** 这条历史结果的代理提醒失败原因是「通知发送权限不可用」。 */
    postingPermissionUnavailable: Boolean = false,
    /** 用户从系统设置返回后，通知发送权限当前是否已经恢复。 */
    postingPermissionNowGranted: Boolean = false,
    onOpenPostingSettings: (() -> Unit)? = null,
) {
    var correctedNow by remember(corrected) { mutableStateOf(corrected) }
    // 刚提交的纠正动作，用来生成规则建议（页面重进后就靠 corrected 标记）
    var correctedTo by remember { mutableStateOf<DecisionAction?>(null) }
    var correcting by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    var alarmSetAt by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    if (pickTime) {
        LaunchedEffect(pickTime) {
            val dialog = TimePickerDialog(
                context,
                { _, hour, minute ->
                    val message = record?.envelope?.title?.ifBlank { "Intent 提醒" } ?: "Intent 提醒"
                    setSystemAlarm(context, hour, minute, message)
                    alarmSetAt = String.format(Locale.getDefault(), "%02d:%02d", hour, minute)
                    pickTime = false
                },
                21,
                0,
                true,
            )
            dialog.setOnCancelListener { pickTime = false }
            dialog.show()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(CardBg)
                    .border(1.dp, DividerSoft, CircleShape)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    tint = TextPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Text("通知详情", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
        }

        if (record == null) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("记录不存在", fontSize = 15.sp, color = TextPrimary)
            }
            return@Column
        }

        val envelope = record.envelope
        val decision = record.decision
        val color = actionColor(decision.action)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(6.dp))

            // 处理结果放在首屏最上面：先看结论和执行结果，再看原因，最后才是通知原文
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(color.copy(alpha = 0.09f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 18.dp, vertical = 16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(44.dp).background(color, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.Notifications,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            actionLabel(decision.action),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = color,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            conclusionText(decision.action),
                            fontSize = 12.sp,
                            color = TextSecondary,
                        )
                    }
                }
                if (proxyAlertStatus != null) {
                    Spacer(Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(CardBg.copy(alpha = 0.72f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                    ) {
                        Text("代理提醒：$proxyAlertStatus", fontSize = 12.sp, color = TextPrimary)
                    }
                }
                if (postingPermissionUnavailable) {
                    Spacer(Modifier.height(10.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFFE8642F).copy(alpha = 0.10f), RoundedCornerShape(14.dp))
                            .border(1.dp, Color(0xFFE8642F).copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                            .padding(12.dp),
                    ) {
                        if (postingPermissionNowGranted) {
                            Text(
                                "通知发送权限已恢复；这条历史结果会保留，新通知会按最新权限处理。",
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                color = TextPrimary,
                            )
                        } else {
                            Text(
                                "下一步：开启通知发送权限，返回后仍会保留这条历史结果。",
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                color = TextPrimary,
                            )
                            if (onOpenPostingSettings != null) {
                                Spacer(Modifier.height(8.dp))
                                Button(
                                    onClick = onOpenPostingSettings,
                                    modifier = Modifier.fillMaxWidth().height(40.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFFE8642F),
                                        contentColor = Color.White,
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Text("去开启通知发送", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // 为什么是这个结果：首屏直接给一句原因，点开才看命中规则与依据
            var reasonOpen by remember { mutableStateOf(false) }
            val reasonSentence = explanationSentence(
                app = appLabel(envelope.packageName),
                ruleName = ruleName,
                action = decision.action,
                source = decision.source,
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(CardBg)
                    .border(1.dp, DividerSoft, RoundedCornerShape(20.dp))
                    .clickable { reasonOpen = !reasonOpen }
                    .padding(18.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("处理原因", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Spacer(Modifier.weight(1f))
                    Text(
                        if (reasonOpen) "收起" else "看完整依据",
                        fontSize = 11.sp,
                        color = TextSecondary,
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        if (reasonOpen) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                        contentDescription = if (reasonOpen) "收起" else "展开",
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = reasonSentence,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = TextPrimary,
                )
                if (reasonOpen) {
                    Spacer(Modifier.height(12.dp))
                    DetailRow(
                        label = "命中规则",
                        value = ruleName ?: if (decision.matchedRuleId != null) {
                            "规则已删除，保留当时的判断结果"
                        } else {
                            "没有命中具体规则，按默认策略处理"
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                    DetailRow(label = "判断来源", value = sourceSentence(decision.source))
                    Spacer(Modifier.height(8.dp))
                    DetailRow(label = "置信等级", value = confidenceSentence(decision.confidence))
                    Spacer(Modifier.height(8.dp))
                    DetailRow(label = "风险", value = riskSentence(decision.risk))
                    Spacer(Modifier.height(8.dp))
                    DetailRow(
                        label = "依据",
                        value = when {
                            ruleName != null -> "按「$ruleName」的应用、关键词与优先级条件逐项匹配"
                            decision.matchedRuleId != null -> "规则已删除，保留当时的匹配条件与结果"
                            decision.reasonCode.startsWith("LOCAL_RULE") -> "按启用规则的应用、关键词与优先级条件逐项匹配"
                            else -> "按安全策略与默认策略的应用类别、字段完整性和风险等级判断"
                        },
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // 通知本体：放在结论和原因之后，避免首屏被原文占满
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CardBg, RoundedCornerShape(20.dp))
                    .border(1.dp, DividerSoft, RoundedCornerShape(20.dp))
                    .padding(18.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .background(color.copy(alpha = 0.12f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            categoryIcon(envelope.categoryHint),
                            contentDescription = null,
                            tint = color,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            appLabel(envelope.packageName),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary,
                        )
                        Text(
                            "${categoryLabel(envelope.categoryHint)} · ${fullTime(envelope.postedAtEpochMillis)}",
                            fontSize = 11.sp,
                            color = TextSecondary,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    envelope.title.ifBlank { "无标题通知" },
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                )
                if (envelope.content.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(envelope.content, fontSize = 13.sp, color = TextSecondary, lineHeight = 20.sp)
                }
            }

            Spacer(Modifier.height(12.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(BrandIndigo.copy(alpha = 0.08f), RoundedCornerShape(20.dp))
                    .border(1.dp, BrandIndigo.copy(alpha = 0.18f), RoundedCornerShape(20.dp))
                    .padding(18.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .background(BrandIndigo.copy(alpha = 0.12f), RoundedCornerShape(11.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.Notifications,
                            contentDescription = null,
                            tint = BrandIndigo,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text("怕忘？", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                }
                alarmSetAt?.let {
                    Spacer(Modifier.height(8.dp))
                    Text("已设好 $it 的闹钟，到点手机会响。", fontSize = 12.sp, color = TextSecondary)
                }
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = { pickTime = true },
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandIndigo,
                        contentColor = Color.White,
                    ),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(
                        if (alarmSetAt == null) "设置闹钟" else "再设一个",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { if (record != null && !correctedNow) correcting = true }
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.Edit,
                    contentDescription = null,
                    tint = if (correctedNow) ProtectGreen else TextSecondary,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    if (correctedNow) "已记录，下次会更准" else "判断不对，帮我纠正",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (correctedNow) ProtectGreen else TextSecondary,
                )
            }

            // 纠错之后的规则建议：把这次纠正落到规则上，才算闭环
            val to = correctedTo
            if (correctedNow && to != null && record != null) {
                Spacer(Modifier.height(4.dp))
                val target = actionLabel(to)
                val suggestion = if (ruleId != null && ruleName != null) {
                    "把规则「$ruleName」的处理方式改成$target"
                } else {
                    "新建一条规则：${categoryLabel(record.envelope.categoryHint)}类通知改为$target"
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceSoft, RoundedCornerShape(16.dp))
                        .border(1.dp, DividerSoft, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                ) {
                    Text("要不要顺手把规则也改一下？", fontSize = 12.sp, color = TextSecondary)
                    Spacer(Modifier.height(6.dp))
                    Text(suggestion, fontSize = 13.sp, color = TextPrimary, lineHeight = 19.sp)
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (ruleId != null) "去改这条规则" else "按这个建规则",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                            modifier = Modifier
                                .background(ProtectGreen, RoundedCornerShape(10.dp))
                                .clickable {
                                    if (ruleId != null) {
                                        onOpenRuleEdit(ruleId)
                                    } else {
                                        onCreateRule(suggestion)
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "先不改",
                            fontSize = 13.sp,
                            color = TextSecondary,
                            modifier = Modifier
                                .clickable { correctedTo = null }
                                .padding(vertical = 9.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (correcting && record != null) {
        CorrectionDialog(
            currentAction = record.decision.action,
            onDismiss = { correcting = false },
            onSubmit = { toAction, reason, note ->
                onCorrect(toAction, reason, note)
                correctedNow = true
                correctedTo = toAction
                correcting = false
            },
        )
    }
}

/** 纠错面板：先选「应该怎么处理」，再选原因；原因选「其他」时必须写一句说明。 */
@Composable
private fun CorrectionDialog(
    currentAction: DecisionAction,
    onDismiss: () -> Unit,
    onSubmit: (DecisionAction, CorrectionReason, String?) -> Unit,
) {
    var toAction by remember { mutableStateOf<DecisionAction?>(null) }
    var reason by remember { mutableStateOf<CorrectionReason?>(null) }
    var note by remember { mutableStateOf("") }

    val actions = listOf(
        DecisionAction.ALERT to "提醒我",
        DecisionAction.PROTECT to "保护起来",
        DecisionAction.SILENCE to "静默不响",
        DecisionAction.DEFER to "稍后再说",
    ).filter { it.first != currentAction }

    val canSubmit = toAction != null && reason != null &&
        (reason != CorrectionReason.OTHER || note.isNotBlank())

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBg,
        title = { Text("这次判断不对？", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text("应该怎么处理", fontSize = 12.sp, color = TextSecondary)
                Spacer(Modifier.height(8.dp))
                actions.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (action, label) ->
                            ChoicePill(
                                text = label,
                                selected = toAction == action,
                                onClick = { toAction = action },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Spacer(Modifier.height(6.dp))
                Text("为什么", fontSize = 12.sp, color = TextSecondary)
                Spacer(Modifier.height(8.dp))
                CorrectionReason.entries.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { item ->
                            ChoicePill(
                                text = item.text,
                                selected = reason == item,
                                onClick = { reason = item },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                }
                if (reason == CorrectionReason.OTHER) {
                    OutlinedTextField(
                        value = note,
                        onValueChange = { if (it.length <= 200) note = it },
                        placeholder = { Text("写一句哪里不对", fontSize = 12.sp) },
                        singleLine = false,
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSubmit(toAction!!, reason!!, note.trim().ifBlank { null }) },
                enabled = canSubmit,
            ) { Text("记录这次纠正") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = TextSecondary) }
        },
    )
}

@Composable
private fun ChoicePill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) BrandIndigo else SurfaceSoft)
            .border(1.dp, if (selected) BrandIndigo else DividerSoft, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            fontSize = 13.sp,
            color = if (selected) Color.White else TextPrimary,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

/** 动作的中文说法，纠错建议和按钮都用这一份。 */

/** 直接往系统时钟里加一个闹钟，跳过时钟 App 的确认界面。 */
private fun setSystemAlarm(context: Context, hour: Int, minute: Int, message: String) {
    val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
        putExtra(AlarmClock.EXTRA_HOUR, hour)
        putExtra(AlarmClock.EXTRA_MINUTES, minute)
        putExtra(AlarmClock.EXTRA_MESSAGE, message.take(30))
        putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

private fun conclusionText(action: DecisionAction): String = when (action) {
    DecisionAction.PROTECT -> "判定为重要通知"
    DecisionAction.ALERT -> "判定为值得提醒"
    DecisionAction.SILENCE -> "判定为静默"
    DecisionAction.ARCHIVE -> "已收进收纳箱，随时能翻到"
    DecisionAction.DEFER -> "判定为暂缓"
}

/**
 * 一句话讲清这条为什么这么处理：谁来的、依据哪条规则、最后去了哪。
 * 详情页展开「处理原因」时先给这句，再往下才是逐项条件。
 *
 * 命中规则但结果被 [DecisionSource.SAFETY_POLICY] 接管时（例如验证码被安全层抬成保护），
 * 不能再把原因归到规则上，要写明是安全保护接管的。
 */
private fun explanationSentence(
    app: String,
    ruleName: String?,
    action: DecisionAction,
    source: DecisionSource,
): String {
    val handling = when (action) {
        DecisionAction.PROTECT -> "原样提醒你"
        DecisionAction.ALERT -> "提醒你看一眼"
        DecisionAction.SILENCE -> "静默处理，不打扰你"
        DecisionAction.ARCHIVE -> "收进收纳箱，不打扰你"
        DecisionAction.DEFER -> "攒起来稍后一起给你"
    }
    val basis = when {
        ruleName != null && source == DecisionSource.SAFETY_POLICY ->
            "命中你设的「$ruleName」，但被安全保护接管"
        ruleName != null -> "命中你设的「$ruleName」"
        else -> "没有命中你的规则，按默认策略"
    }
    return "$app 的这条通知$basis，所以$handling。"
}

private fun fullTime(epochMillis: Long): String =
    SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(epochMillis))


/** 详情里的一行「标签 + 内容」：标签定宽右对齐，几行内容左边缘落在同一条线上。 */
@Composable
private fun DetailRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(
            label,
            fontSize = 12.sp,
            color = TextSecondary,
            textAlign = TextAlign.End,
            modifier = Modifier.width(64.dp),
        )
        Spacer(Modifier.width(14.dp))
        Text(value, fontSize = 12.sp, color = TextPrimary, modifier = Modifier.weight(1f), lineHeight = 18.sp)
    }
}

// 原因码文案统一由 ReasonText.kt 提供，与 contracts/schemas/reason-codes.md 对齐。
