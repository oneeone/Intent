package com.oneeone.intent.feature.rules

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.Rule

private val BrandIndigo: Color
    get() = Color(com.oneeone.intent.feature.common.PaletteFlags.accentArgb)
private val BrandTeal = Color(0xFF0EA08A)
private val AlertOrange = Color(0xFFE8642F)
private val SilentSlate = Color(0xFF64739B)
private val ProtectGreen = Color(0xFF0E9B7E)
private val TextPrimary: Color
    get() = if (com.oneeone.intent.feature.common.PaletteFlags.dark) Color(0xFFEDEFF6) else Color(0xFF161826)
private val TextSecondary: Color
    get() = if (com.oneeone.intent.feature.common.PaletteFlags.dark) Color(0xFF9AA1B4) else Color(0xFF7A8098)
private val DividerSoft: Color
    get() = if (com.oneeone.intent.feature.common.PaletteFlags.dark) Color(0xFF2A2F3C) else Color(0xFFEBEDF5)
private val StrokeSoft: Color
    get() = if (com.oneeone.intent.feature.common.PaletteFlags.dark) Color(0xFF2A2F3C) else Color(0xFFEBEDF5)
private val SurfaceSoft: Color
    get() = if (com.oneeone.intent.feature.common.PaletteFlags.dark) Color(0xFF232733) else Color(0xFFF3F5FA)

/** 卡片底色：夜间换成深灰板。 */
private val CardBg: Color
    get() = if (com.oneeone.intent.feature.common.PaletteFlags.dark) Color(0xFF1B1E28) else Color.White

/** 规则列表的启用状态筛选。数据在页面内筛，数据层始终返回全量。 */
private enum class RuleFilter(val label: String) {
    ALL("全部"),
    ENABLED("已启用"),
    DISABLED("已停用"),
}

@Composable
fun RulesScreen(
    rules: List<Rule>,
    onCreateRule: () -> Unit,
    onToggleRule: (Rule) -> Unit,
    onDeleteRule: (String) -> Unit,
    onEditRule: (Rule) -> Unit,
    onManualCreate: () -> Unit = {},
    hitCounts: Map<String, Int> = emptyMap(),
    onAnchor: (String, androidx.compose.ui.geometry.Rect) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val enabled = rules.count { it.enabled }
    val disabled = rules.size - enabled
    var filter by remember { mutableStateOf(RuleFilter.ALL) }
    // 点「＋」先问一句走哪种方式：说一句话生成，还是手动填字段
    var showCreateChooser by remember { mutableStateOf(false) }
    val visibleRules = when (filter) {
        RuleFilter.ALL -> rules
        RuleFilter.ENABLED -> rules.filter { it.enabled }
        RuleFilter.DISABLED -> rules.filterNot { it.enabled }
    }
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { onAnchor("rules.header", it.boundsInRoot()) }
                .padding(start = 22.dp, end = 20.dp, top = 14.dp, bottom = 4.dp),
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
                    .clickable { showCreateChooser = true },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Add, contentDescription = "新建规则", tint = Color.White, modifier = Modifier.size(22.dp))
            }
        }

        if (rules.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RuleFilter.entries.forEach { item ->
                    val count = when (item) {
                        RuleFilter.ALL -> rules.size
                        RuleFilter.ENABLED -> enabled
                        RuleFilter.DISABLED -> disabled
                    }
                    FilterChip(
                        label = "${item.label} $count",
                        selected = filter == item,
                        onClick = { filter = item },
                    )
                }
            }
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
        } else if (visibleRules.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = if (filter == RuleFilter.DISABLED) "没有已停用的规则" else "没有已启用的规则",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "切换上方的筛选项可查看其余规则",
                    fontSize = 12.sp,
                    color = TextSecondary,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(visibleRules, key = { _, rule -> rule.id }) { index, rule ->
                    RuleCard(
                        rule = rule,
                        hitCount = hitCounts[rule.id] ?: 0,
                        onOpen = { onEditRule(rule) },
                        onToggle = { onToggleRule(rule) },
                        onDelete = { onDeleteRule(rule.id) },
                        modifier = if (index == 0) {
                            Modifier.onGloballyPositioned { onAnchor("rules.card", it.boundsInRoot()) }
                        } else {
                            Modifier
                        },
                    )
                }
            }
        }
    }

    if (showCreateChooser) {
        AlertDialog(
            onDismissRequest = { showCreateChooser = false },
            containerColor = CardBg,
            title = { Text("新建规则", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary) },
            text = {
                Column {
                    CreateChoice(
                        title = "自定义规则",
                        onClick = {
                            showCreateChooser = false
                            onCreateRule()
                        },
                    )
                    Spacer(Modifier.height(10.dp))
                    CreateChoice(
                        title = "默认规则",
                        onClick = {
                            showCreateChooser = false
                            onManualCreate()
                        },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showCreateChooser = false }) { Text("取消", color = TextSecondary) }
            },
        )
    }
}

@Composable
private fun CreateChoice(title: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceSoft)
            .border(1.dp, DividerSoft, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
    ) {
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = TextPrimary)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RuleCard(
    rule: Rule,
    hitCount: Int,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = actionColor(rule.action)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 6.dp,
                shape = RoundedCornerShape(20.dp),
                clip = false,
                ambientColor = Color(0x0F1B1D2B),
                spotColor = Color(0x0F1B1D2B),
            )
            .background(CardBg, RoundedCornerShape(20.dp))
            .border(1.dp, StrokeSoft, RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(onClick = onOpen, onLongClick = onToggle)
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
                // 这条规则实际拦下/提醒了多少条通知，数据由客户端按命中记录统计
                Pill(text = "命中 $hitCount 次", color = TextSecondary)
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
    val apps = if (rule.packageNames.isEmpty()) "全部应用" else rule.packageNames.joinToString("、")
    val parts = mutableListOf("适用应用 $apps")
    if (rule.categories.isNotEmpty()) {
        parts += rule.categories.joinToString("/") { categoryLabel(it) }
    }
    if (rule.keywords.isNotEmpty()) {
        parts += "关键词 " + rule.keywords.joinToString("、")
    }
    return parts.joinToString(" · ")
}

private fun categoryLabel(category: com.oneeone.intent.model.NotificationCategory): String = when (category) {
    com.oneeone.intent.model.NotificationCategory.OTP -> "验证码"
    com.oneeone.intent.model.NotificationCategory.FINANCE -> "账单金融"
    com.oneeone.intent.model.NotificationCategory.HUMAN_MESSAGE -> "人发的消息"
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
private fun FilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) BrandIndigo else SurfaceSoft)
            .border(1.dp, if (selected) BrandIndigo else DividerSoft, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = if (selected) Color.White else TextSecondary,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
        )
    }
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
