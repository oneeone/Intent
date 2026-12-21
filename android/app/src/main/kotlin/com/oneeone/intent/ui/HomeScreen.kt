package com.oneeone.intent.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneeone.intent.data.NotificationRecord
import com.oneeone.intent.feature.common.IntentEmptyState
import com.oneeone.intent.model.AppRunState
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.HealthState
import com.oneeone.intent.model.Rule
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    healthState: HealthState,
    rules: List<Rule>,
    records: List<NotificationRecord>,
    nickname: String?,
    handledToday: Int,
    onToggleProtection: () -> Unit,
    accessGranted: Boolean = healthState.notificationAccessGranted,
    onOpenPermission: () -> Unit = {},
    onOpenHealth: () -> Unit = {},
    onOpenRules: () -> Unit,
    onOpenInbox: () -> Unit,
    onOpenCompleted: () -> Unit,
    onOpenRecord: (String) -> Unit,
    modifier: Modifier = Modifier,
    onAnchor: (String, androidx.compose.ui.geometry.Rect) -> Unit = { _, _ -> },
) {
    val state = resolveRunState(healthState, accessGranted)
    val protectedCount = records.count { it.decision.action == DecisionAction.PROTECT }
    val silentCount = records.count {
        it.decision.action == DecisionAction.SILENCE || it.decision.action == DecisionAction.ARCHIVE
    }
    val alertCount = records.count {
        it.decision.action == DecisionAction.ALERT || it.decision.action == DecisionAction.DEFER
    }
    val enabledRules = rules.count { it.enabled }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(bottom = 28.dp),
    ) {
        item {
            GreetingHeader()
        }
        item {
            StatusCard(
                state = state,
                handled = handledToday,
                onToggle = onToggleProtection,
                onOpenPermission = onOpenPermission,
                onOpenHealth = onOpenHealth,
                onOpenCompleted = onOpenCompleted,
                onAnchor = onAnchor,
            )
        }
        item {
            StatStrip(modifier = Modifier.onGloballyPositioned { onAnchor("home.stats", it.boundsInRoot()) }.padding(horizontal = 20.dp, vertical = 12.dp)) {
                StatTile("$protectedCount", "保护", ProtectGreen, Modifier.weight(1f))
                StatDivider()
                StatTile("$alertCount", "提醒", AlertOrange, Modifier.weight(1f))
                StatDivider()
                StatTile("$silentCount", "收纳", SilentSlate, Modifier.weight(1f))
            }
        }
        item { SectionTitle(text = "规则") }
        item {
            RulesOverview(
                enabled = enabledRules,
                total = rules.size,
                onClick = onOpenRules,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
        item {
            SectionTitle(text = "最近收纳", actionLabel = "全部", onAction = onOpenInbox)
        }
        if (records.isEmpty()) {
            item { IntentEmptyState(title = "暂无记录", detail = "开启保护后，收到的通知会显示在这里") }
        } else {
            items(records.take(2).size) { index ->
                val record = records[index]
                RecordRow(
                    record = record,
                    onClick = { onOpenRecord(record.envelope.notificationKey) },
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 5.dp),
                )
            }
        }
    }
}

@Composable
private fun GreetingHeader() {
    val now = remember {
        val cal = java.util.Calendar.getInstance()
        Triple(
            cal.get(java.util.Calendar.HOUR_OF_DAY),
            cal.get(java.util.Calendar.MONTH) + 1,
            cal.get(java.util.Calendar.DAY_OF_MONTH),
        ) to (cal.get(java.util.Calendar.DAY_OF_WEEK))
    }
    val greeting = when (now.first.first) {
        in 5..10 -> "早上好"
        in 11..12 -> "中午好"
        in 13..17 -> "下午好"
        in 18..22 -> "晚上好"
        else -> "夜深了"
    }
    val weekday = listOf("周日", "周一", "周二", "周三", "周四", "周五", "周六")[
        now.second - 1
    ]
    val dateText = "${now.first.second}月${now.first.third}日 $weekday"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 22.dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column {
            Text(
                text = greeting,
                fontSize = 13.sp,
                color = TextSecondary,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = dateText,
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp,
                color = TextPrimary,
            )
        }
    }
}

@Composable
private fun StatusCard(
    state: AppRunState,
    handled: Int,
    onToggle: () -> Unit,
    onOpenPermission: () -> Unit,
    onOpenHealth: () -> Unit,
    onOpenCompleted: () -> Unit,
    onAnchor: (String, androidx.compose.ui.geometry.Rect) -> Unit = { _, _ -> },
) {
    val copy = runStateCopy(state)
    val running = state == AppRunState.RUNNING || state == AppRunState.DEGRADED
    val colors = when (state) {
        AppRunState.RUNNING, AppRunState.DEGRADED -> accentGradient()
        AppRunState.DANGER_PAUSED -> listOf(Color(0xFFB6534F), Color(0xFF9A4340), Color(0xFF7C3532))
        else -> listOf(Color(0xFF8B93AC), Color(0xFF6E7794), Color(0xFF565F79))
    }
    // 未授权和危险暂停都不该给「开启保护」这种误导按钮，给的是去修问题的入口
    val onPrimary = when (state) {
        AppRunState.UNCONFIGURED -> onOpenPermission
        AppRunState.DANGER_PAUSED -> onOpenHealth
        else -> onToggle
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .onGloballyPositioned { onAnchor("hero", it.boundsInRoot()) }
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(colors))
            .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(28.dp))
            .drawBehind {
                val radius = size.width * 0.52f
                val center = Offset(size.width * 0.94f, size.height * 0.06f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.22f), Color.Transparent),
                        center = center,
                        radius = radius,
                    ),
                    radius = radius,
                    center = center,
                )
                val r2 = size.width * 0.32f
                val c2 = Offset(size.width * 0.06f, size.height * 1.02f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.14f), Color.Transparent),
                        center = c2,
                        radius = r2,
                    ),
                    radius = r2,
                    center = c2,
                )
            },
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(Color.White.copy(alpha = 0.18f), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = when (state) {
                            AppRunState.UNCONFIGURED -> Icons.Filled.Notifications
                            AppRunState.DANGER_PAUSED -> Icons.Filled.Warning
                            AppRunState.READY_PAUSED -> Icons.Filled.Notifications
                            else -> Icons.Filled.Lock
                        },
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = copy.title,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                        color = Color.White,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.95f))
                        .clickable(onClick = onPrimary)
                        .padding(horizontal = 18.dp, vertical = 9.dp),
                ) {
                    Text(
                        text = copy.action ?: "关闭保护",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (running) BrandDeep else Color(0xFF565F79),
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.15f))
                        .clickable(onClick = onOpenCompleted)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = "今日已处理 $handled 条",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.92f),
                    )
                }
            }
        }
    }
}

@Composable
private fun RulesOverview(
    enabled: Int,
    total: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CardSurface(
        modifier = modifier.clickable(onClick = onClick),
        padding = 16.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(icon = Icons.AutoMirrored.Filled.List, tint = BrandIndigo)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("我的规则", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                Spacer(Modifier.height(3.dp))
                Text(
                    text = if (total == 0) "还没有规则，去添加一条" else "$enabled 条已启用 · 共 $total 条",
                    fontSize = 12.sp,
                    color = TextSecondary,
                )
            }
            Text(
                text = if (total == 0) "0%" else "${(enabled * 100 / total)}%",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = BrandIndigo,
            )
            Spacer(Modifier.width(2.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        ThinProgress(
            value = if (total == 0) 0f else enabled.toFloat() / total,
            color = BrandIndigo,
        )
    }
}

@Composable
private fun RecordRow(
    record: NotificationRecord,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val action = record.decision.action
    val color = actionColor(action)
    CardSurface(modifier = modifier.clickable(onClick = onClick), corner = 18.dp, padding = 13.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(
                icon = when (action) {
                    DecisionAction.PROTECT -> Icons.Filled.CheckCircle
                    DecisionAction.ALERT -> Icons.Filled.Notifications
                    DecisionAction.ARCHIVE -> Icons.AutoMirrored.Filled.List
                    DecisionAction.SILENCE -> Icons.Filled.Star
                    DecisionAction.DEFER -> Icons.Filled.Star
                },
                tint = color,
                size = 40.dp,
                corner = 12.dp,
                iconSize = 19.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = record.envelope.title.ifBlank { "无标题通知" },
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextPrimary,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = timeText(record.envelope.postedAtEpochMillis),
                        fontSize = 10.sp,
                        color = TextSecondary,
                    )
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = record.envelope.content.ifBlank { "无正文" },
                    fontSize = 12.sp,
                    color = TextSecondary,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(10.dp))
            Pill(text = actionLabel(action), color = color)
        }
    }
}

private fun timeText(epochMillis: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochMillis))



