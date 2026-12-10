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
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.oneeone.intent.model.Rule

private val BrandIndigo: Color
    get() = Color(com.oneeone.intent.feature.common.PaletteFlags.accentArgb)
private val BrandTeal = Color(0xFF0F9D82)
private val AlertOrange = Color(0xFFE0602A)
private val ProtectGreen = Color(0xFF118A72)
private val TextPrimary: Color
    get() = if (com.oneeone.intent.feature.common.PaletteFlags.dark) Color(0xFFEDEFF6) else Color(0xFF1B1D2B)
private val TextSecondary: Color
    get() = if (com.oneeone.intent.feature.common.PaletteFlags.dark) Color(0xFF9AA1B4) else Color(0xFF6B7086)
/** 卡片底色：夜间换成深灰板。 */
private val CardBg: Color
    get() = if (com.oneeone.intent.feature.common.PaletteFlags.dark) Color(0xFF1B1E28) else Color.White

private val DividerSoft: Color
    get() = if (com.oneeone.intent.feature.common.PaletteFlags.dark) Color(0xFF2A2F3C) else Color(0xFFE7E9F2)
private val FieldSoft: Color
    get() = if (com.oneeone.intent.feature.common.PaletteFlags.dark) Color(0xFF232733) else Color(0xFFF3F5FA)

@Composable
fun RuleEditScreen(
    rule: Rule?,
    onSave: (Rule) -> Unit,
    onBack: () -> Unit,
    isNew: Boolean = false,
    modifier: Modifier = Modifier,
) {
    if (rule == null) {
        Column(modifier = modifier.fillMaxSize().padding(20.dp)) {
            TextButton(onClick = onBack) { Text("← 返回", fontSize = 14.sp, color = BrandIndigo) }
            Spacer(Modifier.height(12.dp))
            Text("规则不存在或已被删除", fontSize = 14.sp, color = TextSecondary)
        }
        return
    }

    var name by remember(rule.id) { mutableStateOf(rule.name) }
    var keywordText by remember(rule.id) {
        mutableStateOf(rule.keywords.joinToString("，"))
    }
    var categories by remember(rule.id) { mutableStateOf(rule.categories) }
    var priorityText by remember(rule.id) { mutableStateOf(rule.priority.toString()) }
    var action by remember(rule.id) { mutableStateOf(rule.action) }
    var showCategories by remember { mutableStateOf(false) }
    var packages by remember(rule.id) { mutableStateOf(rule.packageNames) }
    var showApps by remember { mutableStateOf(false) }
    var customCategory by remember(rule.id) { mutableStateOf("") }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) { Text("← 返回", fontSize = 14.sp, color = BrandIndigo) }
            Spacer(Modifier.weight(1f))
            Text(if (isNew) "新建规则" else "修改规则", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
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
            Text("规则名称", fontSize = 12.sp, color = TextSecondary)
            Spacer(Modifier.height(6.dp))
            EditField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "给这条规则起个名字",
            )

            Spacer(Modifier.height(14.dp))
            Text("关键词", fontSize = 12.sp, color = TextSecondary)
            Spacer(Modifier.height(6.dp))
            EditField(
                value = keywordText,
                onValueChange = { keywordText = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "多个关键词用逗号分开",
            )

            Spacer(Modifier.height(14.dp))
            Text("适用应用", fontSize = 12.sp, color = TextSecondary)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(FieldSoft, RoundedCornerShape(12.dp))
                    .border(1.dp, DividerSoft, RoundedCornerShape(12.dp))
                    .clickable { showApps = true }
                    .padding(horizontal = 14.dp, vertical = 13.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (packages.isEmpty()) "全部应用" else packages.joinToString(" / ") { appName(it) },
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                Text("选择", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = BrandIndigo)
            }

            Spacer(Modifier.height(14.dp))
            Text("分类", fontSize = 12.sp, color = TextSecondary)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(FieldSoft, RoundedCornerShape(12.dp))
                    .border(1.dp, DividerSoft, RoundedCornerShape(12.dp))
                    .clickable { showCategories = true }
                    .padding(horizontal = 14.dp, vertical = 13.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (categories.isEmpty()) {
                        "未指定分类"
                    } else {
                        categories.joinToString(" / ") { category ->
                            if (category == NotificationCategory.UNKNOWN && customCategory.isNotBlank()) {
                                "其他（$customCategory）"
                            } else {
                                categoryName(category)
                            }
                        }
                    },
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                Text("选择", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = BrandIndigo)
            }

            Spacer(Modifier.height(14.dp))
            Text("优先级", fontSize = 12.sp, color = TextSecondary)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicTextField(
                    value = priorityText,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }.take(3)
                        priorityText = if (digits.isEmpty()) "" else digits.toInt().coerceAtMost(100).toString()
                    },
                    singleLine = true,
                    textStyle = TextStyle(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                    ),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .background(FieldSoft, RoundedCornerShape(12.dp))
                        .border(1.dp, DividerSoft, RoundedCornerShape(12.dp)),
                    decorationBox = { innerTextField ->
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) { innerTextField() }
                    },
                )
                Spacer(Modifier.size(10.dp))
                Text("0-100，数字越大优先级越高", fontSize = 11.sp, color = TextSecondary)
            }

            Spacer(Modifier.height(18.dp))
            Text("处理方式", fontSize = 12.sp, color = TextSecondary)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionChip("保护", DecisionAction.PROTECT, ProtectGreen, action) { action = it }
                ActionChip("提醒", DecisionAction.ALERT, AlertOrange, action) { action = it }
                ActionChip("收纳", DecisionAction.ARCHIVE, BrandIndigo, action) { action = it }
            }

            Spacer(Modifier.height(22.dp))
            // 没有任何条件的规则会命中全部通知，等于替用户静音了整个手机，不给保存
            val hasCondition = packages.isNotEmpty() || keywordText.isNotBlank() ||
                categories.isNotEmpty() || customCategory.isNotBlank()
            if (isNew && !hasCondition) {
                Text("至少指定一个应用、关键词或分类，否则这条规则会命中所有通知。", fontSize = 12.sp, color = AlertOrange)
                Spacer(Modifier.height(8.dp))
            }
            Button(
                onClick = {
                    onSave(
                        rule.copy(
                            name = name.trim().ifBlank { rule.name },
                            keywords = (
                                keywordText
                                    .split(',', '，')
                                    .map { it.trim() }
                                    .filter { it.isNotEmpty() } +
                                    // 自己写的分类词没有对应枚举，先当关键词用，本地引擎能匹配上
                                    listOfNotNull(customCategory.trim().takeIf { it.isNotEmpty() })
                                ).toSet(),
                            categories = categories,
                            packageNames = packages,
                            priority = (priorityText.toIntOrNull() ?: rule.priority).coerceIn(0, 100),
                            action = action,
                        ),
                    )
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                enabled = !isNew || hasCondition,
                colors = ButtonDefaults.buttonColors(containerColor = BrandTeal),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(if (isNew) "保存并启用" else "保存修改", fontSize = 15.sp)
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showCategories) {
        AlertDialog(
            onDismissRequest = { showCategories = false },
            title = { Text("选择分类", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column {
                    NotificationCategory.entries.forEach { category ->
                        val checked = category in categories
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    categories = if (checked) categories - category else categories + category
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
                    if (NotificationCategory.UNKNOWN in categories) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = customCategory,
                            onValueChange = { customCategory = it.take(12) },
                            singleLine = true,
                            label = { Text("自己写一个分类") },
                            modifier = Modifier.fillMaxWidth(),
                        )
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

    if (showApps) {
        AlertDialog(
            onDismissRequest = { showApps = false },
            title = { Text("适用应用", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { packages = emptySet() }
                            .padding(vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("全部应用", modifier = Modifier.weight(1f), fontSize = 14.sp, color = TextPrimary)
                        if (packages.isEmpty()) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = BrandIndigo,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    demoApps.forEach { (pkg, label) ->
                        val checked = pkg in packages
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    packages = if (checked) packages - pkg else packages + pkg
                                }
                                .padding(vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(label, modifier = Modifier.weight(1f), fontSize = 14.sp, color = TextPrimary)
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
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "以后在这里授权更多应用，读到系统应用清单后再列出来",
                        fontSize = 11.sp,
                        color = TextSecondary,
                        lineHeight = 16.sp,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showApps = false }) {
                    Text("完成", color = BrandIndigo)
                }
            },
        )
    }
}

/** 演示用的应用清单，接入应用授权后换成真实列表。 */
internal val demoApps = listOf(
    "com.example.chat" to "聊天",
    "com.example.delivery" to "快递",
    "com.example.shop" to "购物",
    "com.example.bank" to "银行",
    "com.example.security" to "安全验证",
)

internal fun appName(packageName: String): String =
    demoApps.firstOrNull { it.first == packageName }?.second ?: packageName.substringAfterLast('.')

@Composable
private fun EditField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium, color = TextPrimary),
        modifier = modifier,
        decorationBox = { innerTextField ->
            Box(
                modifier = Modifier
                    .background(FieldSoft, RoundedCornerShape(12.dp))
                    .border(1.dp, DividerSoft, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 13.dp),
            ) {
                if (value.isEmpty()) {
                    Text(placeholder, fontSize = 15.sp, color = TextSecondary.copy(alpha = 0.6f))
                }
                innerTextField()
            }
        },
    )
}

@Composable
private fun ActionChip(
    label: String,
    value: DecisionAction,
    color: Color,
    current: DecisionAction,
    onSelect: (DecisionAction) -> Unit,
) {
    val isSelected = current == value
    Box(
        modifier = Modifier
            .background(if (isSelected) color else CardBg, RoundedCornerShape(12.dp))
            .border(1.dp, if (isSelected) color else DividerSoft, RoundedCornerShape(12.dp))
            .clickable { onSelect(value) }
            .padding(horizontal = 26.dp, vertical = 11.dp),
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = if (isSelected) Color.White else TextPrimary,
        )
    }
}

private fun categoryName(category: NotificationCategory): String = when (category) {
    NotificationCategory.OTP -> "验证码"
    NotificationCategory.FINANCE -> "金融"
    NotificationCategory.HUMAN_MESSAGE -> "人发的消息"
    NotificationCategory.LOGISTICS -> "物流"
    NotificationCategory.PROMOTION -> "促销"
    NotificationCategory.SYSTEM -> "系统"
    NotificationCategory.UNKNOWN -> "其他"
}
