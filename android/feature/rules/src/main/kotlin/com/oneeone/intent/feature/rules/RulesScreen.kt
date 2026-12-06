package com.oneeone.intent.feature.rules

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.Rule

private val BrandIndigo = Color(0xFF4A5BC4)
private val BrandTeal = Color(0xFF0EA08A)
private val AlertOrange = Color(0xFFE8642F)
private val SilentSlate = Color(0xFF64739B)
private val ProtectGreen = Color(0xFF0E9B7E)
private val TextPrimary = Color(0xFF161826)
private val TextSecondary = Color(0xFF7A8098)
private val DividerSoft = Color(0xFFEBEDF5)
private val StrokeSoft = Color(0xFFEBEDF5)
private val SurfaceSoft = Color(0xFFF3F5FA)

@Composable
fun RulesScreen(
    rules: List<Rule>,
    onCreateRule: () -> Unit,
    onToggleRule: (Rule) -> Unit,
    onDeleteRule: (String) -> Unit,
    onEditRule: (Rule) -> Unit,
    modifier: Modifier = Modifier,
) {
    val enabled = rules.count { it.enabled }
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 22.dp, end = 20.dp, top = 14.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "规则",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp,
                    color = TextPrimary,
                )
                Spacer(Modifier.height(4.dp))
                Text("$enabled 条已启用 · 共 ${rules.size} 条", fontSize = 13.sp, color = TextSecondary)
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .shadow(8.dp, RoundedCornerShape(14.dp), ambientColor = Color(0x2E4A5BC4), spotColor = Color(0x2E4A5BC4))
                    .clip(RoundedCornerShape(14.dp))
                    .background(BrandIndigo)
                    .clickable(onClick = onCreateRule),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Add, contentDescription = "新建规则", tint = Color.White, modifier = Modifier.size(22.dp))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(7.dp)
                    .background(DividerSoft, RoundedCornerShape(50)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(if (rules.isEmpty()) 0f else enabled.toFloat() / rules.size)
                        .height(7.dp)
                        .background(BrandTeal, RoundedCornerShape(50)),
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = if (rules.isEmpty()) "0%" else "${enabled * 100 / rules.size}%",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = BrandTeal,
            )
        }

        if (rules.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .background(BrandIndigo.copy(alpha = 0.10f), RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.AutoMirrored.Filled.List, contentDescription = null, tint = BrandIndigo, modifier = Modifier.size(26.dp))
                }
                Spacer(Modifier.height(14.dp))
                Text("还没有规则", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = TextPrimary)
                Spacer(Modifier.height(6.dp))
                Text("点右上角新建，用一句话描述你的处理习惯", fontSize = 12.sp, color = TextSecondary)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(rules, key = Rule::id) { rule ->
                    RuleCard(
                        rule = rule,
                        onOpen = { onEditRule(rule) },
                        onToggle = { onToggleRule(rule) },
                        onDelete = { onDeleteRule(rule.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun RuleCard(
    rule: Rule,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
) {
    val color = actionColor(rule.action)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = 6.dp,
                shape = RoundedCornerShape(20.dp),
                clip = false,
                ambientColor = Color(0x0F1B1D2B),
                spotColor = Color(0x0F1B1D2B),
            )
            .background(Color.White, RoundedCornerShape(20.dp))
            .border(1.dp, StrokeSoft, RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onOpen)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(color.copy(alpha = 0.12f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = actionIcon(rule.action),
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(21.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = rule.name,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = conditionSummary(rule),
                    fontSize = 12.sp,
                    color = TextSecondary,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(8.dp))
            Switch(checked = rule.enabled, onCheckedChange = { onToggle() })
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                Pill(text = actionLabel(rule.action), color = color)
                Pill(text = "优先级 ${rule.priority}", color = TextSecondary)
                if (rule.timeWindow != null) {
                    Pill(text = "时间窗", color = BrandTeal)
                }
                if (!rule.exceptions.isEmpty) {
                    Pill(text = "有例外", color = AlertOrange)
                }
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onDelete)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "删除规则",
                    tint = TextSecondary,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text("删除", fontSize = 12.sp, color = TextSecondary)
            }
        }
    }
}

private fun actionIcon(action: DecisionAction): ImageVector = when (action) {
    DecisionAction.PROTECT -> Icons.Filled.Lock
    DecisionAction.ALERT -> Icons.Filled.Notifications
    DecisionAction.ARCHIVE -> Icons.AutoMirrored.Filled.List
    DecisionAction.SILENCE -> Icons.Filled.Star
    DecisionAction.DEFER -> Icons.Filled.CheckCircle
}

private fun conditionSummary(rule: Rule): String {
    val parts = mutableListOf<String>()
    if (rule.categories.isNotEmpty()) {
        parts += rule.categories.joinToString("/") { categoryLabel(it) }
    }
    if (rule.keywords.isNotEmpty()) {
        parts += "关键词 " + rule.keywords.joinToString("、")
    }
    if (rule.packageNames.isNotEmpty()) {
        parts += "应用 " + rule.packageNames.joinToString()
    }
    return if (parts.isEmpty()) "全部通知" else parts.joinToString(" · ")
}

private fun categoryLabel(category: com.oneeone.intent.model.NotificationCategory): String = when (category) {
    com.oneeone.intent.model.NotificationCategory.OTP -> "验证码"
    com.oneeone.intent.model.NotificationCategory.FINANCE -> "账单金融"
    com.oneeone.intent.model.NotificationCategory.HUMAN_MESSAGE -> "人发消息"
    com.oneeone.intent.model.NotificationCategory.LOGISTICS -> "物流"
    com.oneeone.intent.model.NotificationCategory.PROMOTION -> "促销"
    com.oneeone.intent.model.NotificationCategory.SYSTEM -> "系统"
    com.oneeone.intent.model.NotificationCategory.UNKNOWN -> "其他"
}

private fun actionLabel(action: DecisionAction): String = when (action) {
    DecisionAction.PROTECT -> "保护"
    DecisionAction.ALERT -> "提醒"
    DecisionAction.SILENCE -> "静默"
    DecisionAction.ARCHIVE -> "收纳"
    DecisionAction.DEFER -> "延后"
}

private fun actionColor(action: DecisionAction): Color = when (action) {
    DecisionAction.PROTECT -> ProtectGreen
    DecisionAction.ALERT -> AlertOrange
    DecisionAction.SILENCE -> SilentSlate
    DecisionAction.ARCHIVE -> BrandIndigo
    DecisionAction.DEFER -> Color(0xFF8A6BBE)
}

@Composable
private fun Pill(text: String, color: Color) {
    Box(
        modifier = Modifier
            .background(color.copy(alpha = 0.10f), RoundedCornerShape(50))
            .padding(horizontal = 9.dp, vertical = 3.dp),
    ) {
        Text(text, fontSize = 10.sp, color = color, fontWeight = FontWeight.Medium)
    }
}

