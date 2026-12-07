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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val TextPrimary: Color
    get() = if (com.oneeone.intent.model.PaletteFlags.dark) Color(0xFFEDEFF6) else Color(0xFF161826)
private val TextSecondary: Color
    get() = if (com.oneeone.intent.model.PaletteFlags.dark) Color(0xFF9AA1B4) else Color(0xFF7A8098)
private val DividerSoft: Color
    get() = if (com.oneeone.intent.model.PaletteFlags.dark) Color(0xFF2A2F3C) else Color(0xFFEBEDF5)
private val SurfaceSoft: Color
    get() = if (com.oneeone.intent.model.PaletteFlags.dark) Color(0xFF232733) else Color(0xFFF3F5FA)

/** 卡片底色：夜间换成深灰板。 */
private val CardBg: Color
    get() = if (com.oneeone.intent.model.PaletteFlags.dark) Color(0xFF1B1E28) else Color.White
private val ProtectGreen = Color(0xFF0E9B7E)

@Composable
fun InboxDetailScreen(
    record: NotificationRecord?,
    onBack: () -> Unit,
    ruleName: String? = null,
    modifier: Modifier = Modifier,
) {
    var corrected by remember { mutableStateOf(false) }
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

            // 通知本体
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

            // 处理结果：只说结论
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(color.copy(alpha = 0.09f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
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

            Spacer(Modifier.height(12.dp))

            // 为什么是这个结果：外面只留一句原因，点开才看命中规则与依据
            var reasonOpen by remember { mutableStateOf(false) }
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
                    Icon(
                        if (reasonOpen) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                        contentDescription = if (reasonOpen) "收起" else "展开",
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = reasonSentence(decision.reasonCode),
                    fontSize = 13.sp,
                    color = TextSecondary,
                    maxLines = if (reasonOpen) Int.MAX_VALUE else 1,
                    overflow = TextOverflow.Ellipsis,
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
                    DetailRow(label = "依据", value = "本地规则判断，不上传通知内容")
                }
            }

            Spacer(Modifier.height(12.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFF0F2FE), RoundedCornerShape(20.dp))
                    .border(1.dp, Color(0xFFE2E6FB), RoundedCornerShape(20.dp))
                    .padding(18.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .background(Color(0xFF4A5BC4).copy(alpha = 0.12f), RoundedCornerShape(11.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.Notifications,
                            contentDescription = null,
                            tint = Color(0xFF4A5BC4),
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
                        containerColor = Color(0xFF4A5BC4),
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
                    .clickable { corrected = true }
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.Edit,
                    contentDescription = null,
                    tint = if (corrected) ProtectGreen else TextSecondary,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    if (corrected) "已记录，下次会更准" else "判断不对，帮我纠正",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (corrected) ProtectGreen else TextSecondary,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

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
    DecisionAction.PROTECT -> "重要通知，已原样提醒你"
    DecisionAction.ALERT -> "值得一看，已提醒你"
    DecisionAction.SILENCE -> "不重要，已静默，没打扰你"
    DecisionAction.ARCHIVE -> "已收进收纳箱，随时能翻到"
    DecisionAction.DEFER -> "先攒着，稍后一起给你"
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
