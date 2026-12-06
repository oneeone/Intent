package com.oneeone.intent.feature.inbox

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneeone.intent.data.NotificationRecord
import com.oneeone.intent.model.DecisionAction
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val BrandIndigo = Color(0xFF3B4BA8)
private val BrandTeal = Color(0xFF0F9D82)
private val AlertOrange = Color(0xFFE0602A)
private val SilentSlate = Color(0xFF5A6A8A)
private val ProtectGreen = Color(0xFF118A72)
private val TextPrimary = Color(0xFF1B1D2B)
private val TextSecondary = Color(0xFF6B7086)
private val DividerSoft = Color(0xFFE7E9F2)
private val SurfaceSoft = Color(0xFFF4F5FA)

private enum class InboxFilter(val label: String) {
    ALL("全部"),
    PROTECT("保护"),
    ALERT("提醒"),
    SILENT("收纳"),
}

@Composable
fun InboxScreen(
    records: List<NotificationRecord>,
    onOpenDetail: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var filter by remember { mutableStateOf(InboxFilter.ALL) }

    val filtered = when (filter) {
        InboxFilter.ALL -> records
        InboxFilter.PROTECT -> records.filter { it.decision.action == DecisionAction.PROTECT }
        InboxFilter.ALERT -> records.filter { it.decision.action == DecisionAction.ALERT }
        InboxFilter.SILENT -> records.filter {
            it.decision.action == DecisionAction.SILENCE || it.decision.action == DecisionAction.ARCHIVE
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp)) {
            Text("收纳箱", fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
            Spacer(Modifier.height(4.dp))
            Text("合成通知，不包含真实个人数据", fontSize = 13.sp, color = TextSecondary)
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            InboxFilter.entries.forEach { item ->
                FilterChip(
                    label = item.label,
                    selected = filter == item,
                    onClick = { filter = item },
                )
            }
        }

        if (filtered.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("这里还没有通知", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = TextPrimary)
                Spacer(Modifier.height(6.dp))
                Text("被裁决过的通知会按结果归档到这里", fontSize = 12.sp, color = TextSecondary)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(filtered) { _, record ->
                    val index = records.indexOf(record)
                    InboxCard(record = record, onClick = { if (index >= 0) onOpenDetail(index) })
                }
            }
        }
    }
}

@Composable
private fun FilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .background(
                if (selected) BrandIndigo else Color.White,
                RoundedCornerShape(50),
            )
            .border(
                1.dp,
                if (selected) BrandIndigo else DividerSoft,
                RoundedCornerShape(50),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 7.dp),
    ) {
        Text(
            label,
            fontSize = 12.sp,
            color = if (selected) Color.White else TextSecondary,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun InboxCard(record: NotificationRecord, onClick: () -> Unit) {
    val action = record.decision.action
    val color = actionColor(action)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White, RoundedCornerShape(16.dp))
            .border(1.dp, DividerSoft, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(SurfaceSoft, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = appInitial(record.envelope.packageName),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = BrandIndigo,
            )
        }
        Spacer(Modifier.size(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = record.envelope.title.ifBlank { "无标题通知" },
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.size(8.dp))
                Text(timeText(record.envelope.postedAtEpochMillis), fontSize = 10.sp, color = TextSecondary)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = record.envelope.content.ifBlank { "无正文" },
                fontSize = 12.sp,
                color = TextSecondary,
                maxLines = 2,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill(text = actionLabel(action), color = color)
                Pill(text = record.decision.reasonCode, color = TextSecondary)
            }
        }
    }
}

private fun appInitial(packageName: String): String {
    val last = packageName.substringAfterLast('.')
    return last.take(1).uppercase().ifBlank { "A" }
}

private fun timeText(epochMillis: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochMillis))

internal fun actionLabel(action: DecisionAction): String = when (action) {
    DecisionAction.PROTECT -> "保护"
    DecisionAction.ALERT -> "提醒"
    DecisionAction.SILENCE -> "静默"
    DecisionAction.ARCHIVE -> "收纳"
    DecisionAction.DEFER -> "延后"
}

internal fun actionColor(action: DecisionAction): Color = when (action) {
    DecisionAction.PROTECT -> ProtectGreen
    DecisionAction.ALERT -> AlertOrange
    DecisionAction.SILENCE -> SilentSlate
    DecisionAction.ARCHIVE -> BrandIndigo
    DecisionAction.DEFER -> Color(0xFF8A6BBE)
}

@Composable
internal fun Pill(text: String, color: Color) {
    Box(
        modifier = Modifier
            .background(color.copy(alpha = 0.10f), RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(text, fontSize = 10.sp, color = color, fontWeight = FontWeight.Medium)
    }
}
