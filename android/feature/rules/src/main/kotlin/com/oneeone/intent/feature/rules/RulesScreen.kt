package com.oneeone.intent.feature.rules

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.Rule

private val BrandIndigo = Color(0xFF3B4BA8)
private val BrandTeal = Color(0xFF0F9D82)
private val AlertOrange = Color(0xFFE0602A)
private val SilentSlate = Color(0xFF5A6A8A)
private val ProtectGreen = Color(0xFF118A72)
private val TextPrimary = Color(0xFF1B1D2B)
private val TextSecondary = Color(0xFF6B7086)
private val DividerSoft = Color(0xFFE7E9F2)

@Composable
fun RulesScreen(
    rules: List<Rule>,
    onCreateRule: () -> Unit,
    onToggleRule: (Rule) -> Unit,
    onDeleteRule: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val enabled = rules.count { it.enabled }
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("规则", fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                Spacer(Modifier.height(4.dp))
                Text("本地匹配优先，命中安全策略时强制保护", fontSize = 13.sp, color = TextSecondary)
            }
            Button(
                onClick = onCreateRule,
                colors = ButtonDefaults.buttonColors(containerColor = BrandIndigo),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("新建", fontSize = 14.sp)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("已启用 $enabled / ${rules.size}", fontSize = 13.sp, color = TextSecondary)
            Text("按优先级从高到低匹配", fontSize = 12.sp, color = TextSecondary)
        }
        Spacer(Modifier.height(8.dp))
        Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(6.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .background(DividerSoft, RoundedCornerShape(50)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(if (rules.isEmpty()) 0f else enabled.toFloat() / rules.size)
                        .height(6.dp)
                        .background(BrandTeal, RoundedCornerShape(50)),
                )
            }
        }

        if (rules.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("还没有规则", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = TextPrimary)
                Spacer(Modifier.height(6.dp))
                Text("点右上角新建，用一句话描述你的处理习惯", fontSize = 12.sp, color = TextSecondary)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(rules, key = Rule::id) { rule ->
                    RuleCard(
                        rule = rule,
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
    onToggle: () -> Unit,
    onDelete: () -> Unit,
) {
    val color = actionColor(rule.action)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White, RoundedCornerShape(16.dp))
            .border(1.dp, DividerSoft, RoundedCornerShape(16.dp)),
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(112.dp)
                .background(color, RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp)),
        )
        Column(modifier = Modifier.weight(1f).padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    rule.name,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                Switch(checked = rule.enabled, onCheckedChange = { onToggle() })
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill(text = actionLabel(rule.action), color = color)
                Pill(text = "优先级 ${rule.priority}", color = TextSecondary)
                if (rule.timeWindow != null) {
                    Pill(text = "时间窗", color = BrandTeal)
                }
                if (!rule.exceptions.isEmpty) {
                    Pill(text = "有例外", color = AlertOrange)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(text = conditionSummary(rule), fontSize = 12.sp, color = TextSecondary)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("v${rule.version} · ${rule.id}", fontSize = 10.sp, color = TextSecondary)
                TextButton(onClick = onDelete) {
                    Text("删除", fontSize = 12.sp, color = AlertOrange)
                }
            }
        }
    }
}

private fun conditionSummary(rule: Rule): String {
    val parts = mutableListOf<String>()
    if (rule.categories.isNotEmpty()) {
        parts += "分类：" + rule.categories.joinToString { it.name }
    }
    if (rule.keywords.isNotEmpty()) {
        parts += "关键词：" + rule.keywords.joinToString()
    }
    if (rule.packageNames.isNotEmpty()) {
        parts += "应用：" + rule.packageNames.joinToString()
    }
    return if (parts.isEmpty()) "无条件：匹配全部通知" else parts.joinToString(" · ")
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
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(text, fontSize = 10.sp, color = color, fontWeight = FontWeight.Medium)
    }
}
