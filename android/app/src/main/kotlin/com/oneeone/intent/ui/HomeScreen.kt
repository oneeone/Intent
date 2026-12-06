package com.oneeone.intent.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneeone.intent.data.NotificationRecord
import com.oneeone.intent.model.AppRunState
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.HealthState
import com.oneeone.intent.model.Rule

@Composable
fun HomeScreen(
    healthState: HealthState,
    rules: List<Rule>,
    records: List<NotificationRecord>,
    onToggleProtection: () -> Unit,
    onOpenRules: () -> Unit,
    onOpenInbox: () -> Unit,
    onOpenHealth: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val running = healthState.appState == AppRunState.RUNNING || healthState.appState == AppRunState.DEGRADED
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
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item {
            PageHeader(title = "意图", subtitle = "本地完成裁决，云端只提供建议")
        }
        item {
            StatusCard(
                running = running,
                appState = healthState.appState,
                limitations = healthState.limitations,
                onToggle = onToggleProtection,
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StatTile("$protectedCount", "保护", ProtectGreen, Modifier.weight(1f))
                StatTile("$silentCount", "收纳", SilentSlate, Modifier.weight(1f))
                StatTile("$alertCount", "提醒", AlertOrange, Modifier.weight(1f))
            }
        }
        item {
            Panel(modifier = Modifier.padding(horizontal = 20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("规则", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Text("$enabledRules / ${rules.size} 启用", fontSize = 13.sp, color = TextSecondary)
                }
                Spacer(Modifier.height(10.dp))
                ThinProgress(
                    value = if (rules.isEmpty()) 0f else enabledRules.toFloat() / rules.size,
                    color = BrandIndigo,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = if (rules.isEmpty()) "还没有规则，去规则页新建一条" else "本地规则优先，命中安全策略时强制保护",
                    fontSize = 12.sp,
                    color = TextSecondary,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "管理规则 →",
                    fontSize = 13.sp,
                    color = BrandIndigo,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.clickable(onClick = onOpenRules),
                )
            }
        }
        item {
            SectionTitle(
                text = "最近收纳",
                actionLabel = "全部",
                onAction = onOpenInbox,
            )
        }
        if (records.isEmpty()) {
            item { EmptyBlock("暂无记录", "发送一条 Fake 通知后，裁决结果会出现在这里") }
        } else {
            items(records.take(3).size) { index ->
                val record = records[index]
                RecordRow(record = record, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
            }
        }
        item {
            SectionTitle(text = "运行能力", actionLabel = "详情", onAction = onOpenHealth)
        }
        item {
            Panel(modifier = Modifier.padding(horizontal = 20.dp)) {
                CapabilityLine("监听连接", healthState.listenerConnected)
                CapabilityLine("通知访问", healthState.notificationAccessGranted)
                CapabilityLine("免打扰策略", healthState.policyAccessGranted)
                CapabilityLine("代理提醒", healthState.proxyAlertAvailable)
            }
        }
    }
}

@Composable
private fun StatusCard(
    running: Boolean,
    appState: AppRunState,
    limitations: List<String>,
    onToggle: () -> Unit,
) {
    val colors = if (running) {
        listOf(Color(0xFF11A98C), Color(0xFF0C7F6A))
    } else {
        listOf(Color(0xFF7E86A0), Color(0xFF5A6076))
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(colors))
            .padding(20.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.9f)),
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    text = if (running) "保护中" else "已暂停",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                Spacer(Modifier.size(10.dp))
                Box(
                    modifier = Modifier
                        .background(Color.White.copy(alpha = 0.18f), RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                ) {
                    Text(appState.name, fontSize = 10.sp, color = Color.White)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (running) "重要通知会提醒，其余安静收纳" else "所有通知不会被处理",
                fontSize = 13.sp,
                color = Color.White.copy(alpha = 0.9f),
            )
            if (limitations.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(limitations.first(), fontSize = 11.sp, color = Color.White.copy(alpha = 0.75f))
            }
            Spacer(Modifier.height(16.dp))
            Box(
                modifier = Modifier
                    .background(Color.White, RoundedCornerShape(12.dp))
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 18.dp, vertical = 9.dp),
            ) {
                Text(
                    text = if (running) "暂停保护" else "开启保护",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (running) Color(0xFF0C7F6A) else Color(0xFF5A6076),
                )
            }
        }
    }
}

@Composable
private fun CapabilityLine(label: String, available: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, fontSize = 13.sp, color = TextSecondary)
        Pill(
            text = if (available) "可用" else "不可用",
            color = if (available) ProtectGreen else AlertOrange,
        )
    }
}

@Composable
private fun RecordRow(record: NotificationRecord, modifier: Modifier = Modifier) {
    val action = record.decision.action
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.White, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = record.envelope.title.ifBlank { "无标题通知" },
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = TextPrimary,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = record.envelope.content.ifBlank { "无正文" },
                fontSize = 12.sp,
                color = TextSecondary,
                maxLines = 1,
            )
        }
        Pill(text = actionLabel(action), color = actionColor(action))
    }
}
