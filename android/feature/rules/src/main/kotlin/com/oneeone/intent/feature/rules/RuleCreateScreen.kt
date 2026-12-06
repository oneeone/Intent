package com.oneeone.intent.feature.rules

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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.RuleDraft

private val BrandIndigo = Color(0xFF3B4BA8)
private val BrandTeal = Color(0xFF0F9D82)
private val AlertOrange = Color(0xFFE0602A)
private val ProtectGreen = Color(0xFF118A72)
private val TextPrimary = Color(0xFF1B1D2B)
private val TextSecondary = Color(0xFF6B7086)
private val DividerSoft = Color(0xFFE7E9F2)

private val examples = listOf(
    "把电商促销通知都收起来，不要响",
    "家人和同事的消息一定要提醒我",
    "晚上十一点以后除了验证码都别提醒",
)

@Composable
fun RuleCreateScreen(
    draft: RuleDraft?,
    compiling: Boolean,
    message: String?,
    prefill: String? = null,
    onPropose: (String) -> Unit,
    onSave: (RuleDraft) -> Unit,
    onDiscard: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var step by rememberSaveable { mutableIntStateOf(1) }
    var text by rememberSaveable { mutableStateOf("") }
    var savedName by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(prefill) {
        if (!prefill.isNullOrBlank()) {
            text = prefill
            step = 1
        }
    }

    LaunchedEffect(draft) {
        if (draft != null) step = 2
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) { Text("← 返回", fontSize = 14.sp, color = BrandIndigo) }
            Spacer(Modifier.weight(1f))
            StepIndicator(step)
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.padding(horizontal = 16.dp))
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            when (step) {
                1 -> StepOne(
                    text = text,
                    onTextChange = { text = it },
                    compiling = compiling,
                    message = message,
                    onPropose = { onPropose(text) },
                )
                2 -> StepTwo(
                    draft = draft,
                    onSave = { updated ->
                        savedName = updated.name
                        onSave(updated)
                        step = 3
                    },
                    onDiscard = {
                        onDiscard()
                        step = 1
                    },
                )
                else -> StepThree(
                    ruleName = savedName,
                    onBackToList = onBack,
                    onCreateAnother = {
                        text = ""
                        savedName = ""
                        onDiscard()
                        step = 1
                    },
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun StepIndicator(step: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (1..3).forEach { index ->
            Box(
                modifier = Modifier
                    .width(if (index == step) 22.dp else 8.dp)
                    .height(6.dp)
                    .background(
                        if (index <= step) BrandIndigo else DividerSoft,
                        RoundedCornerShape(50),
                    ),
            )
        }
    }
}

@Composable
private fun StepOne(
    text: String,
    onTextChange: (String) -> Unit,
    compiling: Boolean,
    message: String?,
    onPropose: () -> Unit,
) {
    Text("规则设定", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
    Spacer(Modifier.height(6.dp))
    Text("说清楚什么通知、怎么处理，云端只负责生成草稿", fontSize = 13.sp, color = TextSecondary)
    Spacer(Modifier.height(18.dp))
    OutlinedTextField(
        value = text,
        onValueChange = onTextChange,
        modifier = Modifier.fillMaxWidth().height(120.dp),
        placeholder = { Text("例如：所有外卖优惠通知静默收纳，不要打扰我") },
        shape = RoundedCornerShape(14.dp),
    )
    Spacer(Modifier.height(14.dp))
    Text("常见说法", fontSize = 12.sp, color = TextSecondary)
    Spacer(Modifier.height(8.dp))
    examples.forEach { example ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
                .background(Color.White, RoundedCornerShape(12.dp))
                .border(1.dp, DividerSoft, RoundedCornerShape(12.dp))
                .clickable { onTextChange(example) }
                .padding(12.dp),
        ) {
            Text(example, fontSize = 13.sp, color = TextPrimary)
        }
    }
    if (message != null) {
        Spacer(Modifier.height(6.dp))
        Text(message, fontSize = 12.sp, color = AlertOrange)
    }
    Spacer(Modifier.height(16.dp))
    Button(
        onClick = onPropose,
        enabled = !compiling,
        modifier = Modifier.fillMaxWidth().height(48.dp),
        colors = ButtonDefaults.buttonColors(containerColor = BrandIndigo),
        shape = RoundedCornerShape(14.dp),
    ) {
        Text(if (compiling) "正在生成…" else "生成", fontSize = 15.sp)
    }
}

@Composable
private fun StepTwo(
    draft: RuleDraft?,
    onSave: (RuleDraft) -> Unit,
    onDiscard: () -> Unit,
) {
    if (draft == null) {
        Text("草稿已失效，请重新描述", fontSize = 14.sp, color = TextSecondary)
        return
    }
    var selectedAction by remember(draft) { mutableStateOf(draft.action) }
    var selectedCategories by remember(draft) { mutableStateOf(draft.categories) }
    var priorityText by remember(draft) {
        mutableStateOf(draft.priority.coerceIn(0, 100).toString())
    }
    var showCategories by remember { mutableStateOf(false) }

    Text("确认草稿", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
    Spacer(Modifier.height(6.dp))
    Text("规则必须经你确认后才会保存", fontSize = 13.sp, color = TextSecondary)
    Spacer(Modifier.height(16.dp))

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White, RoundedCornerShape(16.dp))
            .border(1.dp, DividerSoft, RoundedCornerShape(16.dp))
            .padding(16.dp),
    ) {
        Text(draft.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showCategories = true }
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("分类", fontSize = 12.sp, color = TextSecondary)
            Text(
                text = if (selectedCategories.isEmpty()) {
                    "去选择"
                } else {
                    selectedCategories.joinToString(" / ") { categoryName(it) }
                },
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = BrandIndigo,
            )
        }
        DetailLine("关键词", if (draft.keywords.isEmpty()) "未指定" else draft.keywords.joinToString())
        DetailLine("应用", if (draft.packageNames.isEmpty()) "全部应用" else draft.packageNames.joinToString())
        Spacer(Modifier.height(8.dp))
        Text("优先级", fontSize = 12.sp, color = TextSecondary)
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(
                value = priorityText,
                onValueChange = { raw ->
                    val digits = raw.filter { it.isDigit() }.take(3)
                    priorityText = if (digits.isEmpty()) {
                        ""
                    } else {
                        digits.toInt().coerceAtMost(100).toString()
                    }
                },
                singleLine = true,
                textStyle = TextStyle(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.width(80.dp),
                decorationBox = { innerTextField ->
                    Box(
                        modifier = Modifier
                            .background(Color(0xFFF3F5FA), RoundedCornerShape(10.dp))
                            .border(1.dp, DividerSoft, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) { innerTextField() }
                },
            )
            Spacer(Modifier.width(10.dp))
            Text("0-100，数字越大优先级越高", fontSize = 11.sp, color = TextSecondary)
        }
    }

    Spacer(Modifier.height(16.dp))
    Text("处理方式", fontSize = 13.sp, color = TextSecondary)
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ActionChip("保护", DecisionAction.PROTECT, ProtectGreen, selectedAction) { selectedAction = it }
        ActionChip("提醒", DecisionAction.ALERT, AlertOrange, selectedAction) { selectedAction = it }
        ActionChip("收纳", DecisionAction.ARCHIVE, BrandIndigo, selectedAction) { selectedAction = it }
    }

    Spacer(Modifier.height(20.dp))
    Button(
        onClick = {
            onSave(
                draft.copy(
                    action = selectedAction,
                    categories = selectedCategories,
                    priority = (priorityText.toIntOrNull() ?: draft.priority).coerceIn(0, 100),
                ),
            )
        },
        modifier = Modifier.fillMaxWidth().height(48.dp),
        colors = ButtonDefaults.buttonColors(containerColor = BrandTeal),
        shape = RoundedCornerShape(14.dp),
    ) {
        Text("确认并保存", fontSize = 15.sp)
    }
    Spacer(Modifier.height(8.dp))
    TextButton(onClick = onDiscard, modifier = Modifier.fillMaxWidth()) {
        Text("重新描述", fontSize = 13.sp, color = TextSecondary)
    }

    if (showCategories) {
        AlertDialog(
            onDismissRequest = { showCategories = false },
            title = { Text("选择分类", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column {
                    NotificationCategory.entries.forEach { category ->
                        val checked = category in selectedCategories
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedCategories = if (checked) {
                                        selectedCategories - category
                                    } else {
                                        selectedCategories + category
                                    }
                                }
                                .padding(vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = categoryName(category),
                                modifier = Modifier.weight(1f),
                                fontSize = 14.sp,
                                color = TextPrimary,
                            )
                            if (checked) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = BrandIndigo,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCategories = false }) {
                    Text("完成", color = BrandIndigo)
                }
            },
        )
    }
}

private fun categoryName(category: NotificationCategory): String = when (category) {
    NotificationCategory.OTP -> "验证码"
    NotificationCategory.FINANCE -> "金融"
    NotificationCategory.HUMAN_MESSAGE -> "人发消息"
    NotificationCategory.LOGISTICS -> "物流"
    NotificationCategory.PROMOTION -> "促销"
    NotificationCategory.SYSTEM -> "系统"
    NotificationCategory.UNKNOWN -> "其他"
}

@Composable
private fun StepThree(
    ruleName: String,
    onBackToList: () -> Unit,
    onCreateAnother: () -> Unit,
) {
    Spacer(Modifier.height(40.dp))
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .height(56.dp)
                .background(ProtectGreen.copy(alpha = 0.12f), CircleShape)
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("✓", fontSize = 26.sp, color = ProtectGreen, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(18.dp))
        Text("规则已保存", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
        Spacer(Modifier.height(6.dp))
        Text(ruleName.ifBlank { "新规则" }, fontSize = 14.sp, color = TextSecondary)
        Spacer(Modifier.height(10.dp))
        Text(
            "已加入本地规则引擎，下一条通知到达时会立即生效",
            fontSize = 12.sp,
            color = TextSecondary,
        )
    }
    Spacer(Modifier.height(28.dp))
    Button(
        onClick = onBackToList,
        modifier = Modifier.fillMaxWidth().height(48.dp),
        colors = ButtonDefaults.buttonColors(containerColor = BrandIndigo),
        shape = RoundedCornerShape(14.dp),
    ) {
        Text("回到规则列表", fontSize = 15.sp)
    }
    Spacer(Modifier.height(10.dp))
    TextButton(onClick = onCreateAnother, modifier = Modifier.fillMaxWidth()) {
        Text("再建一条", fontSize = 13.sp, color = BrandIndigo)
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, fontSize = 12.sp, color = TextSecondary)
        Text(value, fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ActionChip(
    label: String,
    action: DecisionAction,
    color: Color,
    selected: DecisionAction,
    onSelect: (DecisionAction) -> Unit,
) {
    val isSelected = selected == action
    Box(
        modifier = Modifier
            .background(
                if (isSelected) color else Color.White,
                RoundedCornerShape(12.dp),
            )
            .border(1.dp, if (isSelected) color else DividerSoft, RoundedCornerShape(12.dp))
            .clickable { onSelect(action) }
            .padding(horizontal = 18.dp, vertical = 10.dp),
    ) {
        Text(
            label,
            fontSize = 13.sp,
            color = if (isSelected) Color.White else TextPrimary,
            fontWeight = FontWeight.Medium,
        )
    }
}

private fun confidenceLabel(name: String): String = when (name) {
    "HIGH" -> "高"
    "MEDIUM" -> "中"
    "LOW" -> "低"
    else -> name
}
