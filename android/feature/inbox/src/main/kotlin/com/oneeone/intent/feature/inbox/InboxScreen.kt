package com.oneeone.intent.feature.inbox

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneeone.intent.data.NotificationRecord
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.NotificationCategory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    onComplete: (NotificationRecord) -> Unit,
    onAdd: (String, String, DecisionAction, NotificationCategory, String?) -> Unit = { _, _, _, _, _ -> },
    modifier: Modifier = Modifier,
) {
    var filter by remember { mutableStateOf(InboxFilter.ALL) }
    var showAddDialog by remember { mutableStateOf(false) }

    val filtered = when (filter) {
        InboxFilter.ALL -> records
        InboxFilter.PROTECT -> records.filter { it.decision.action == DecisionAction.PROTECT }
        InboxFilter.ALERT -> records.filter { it.decision.action == DecisionAction.ALERT }
        InboxFilter.SILENT -> records.filter {
            it.decision.action == DecisionAction.SILENCE || it.decision.action == DecisionAction.ARCHIVE
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 22.dp, end = 20.dp, top = 14.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "收纳箱",
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp,
                color = TextPrimary,
            )
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .background(SurfaceSoft, RoundedCornerShape(50))
                    .padding(horizontal = 9.dp, vertical = 3.dp),
            ) {
                Text("共 ${records.size} 条", fontSize = 11.sp, color = TextSecondary)
            }
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .background(BrandIndigo.copy(alpha = 0.10f), RoundedCornerShape(50))
                    .clickable { showAddDialog = true },
                contentAlignment = Alignment.Center,
            ) {
                Text("＋", fontSize = 15.sp, color = BrandIndigo, fontWeight = FontWeight.Medium)
            }
        }

        if (showAddDialog) {
            AddRecordDialog(
                onDismiss = { showAddDialog = false },
                onConfirm = { title, content, action, category, custom ->
                    onAdd(title, content, action, category, custom)
                    showAddDialog = false
                },
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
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
                modifier = Modifier.fillMaxWidth().padding(vertical = 56.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .background(BrandIndigo.copy(alpha = 0.10f), RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Notifications,
                        contentDescription = null,
                        tint = BrandIndigo,
                        modifier = Modifier.size(26.dp),
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text("这里还没有通知", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = TextPrimary)
                Spacer(Modifier.height(6.dp))
                Text("被裁决过的通知会按结果归档到这里", fontSize = 12.sp, color = TextSecondary)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(filtered, key = { _, record -> record.envelope.notificationKey }) { _, record ->
                    val index = records.indexOf(record)
                    val dismissState = rememberSwipeToDismissBoxState(
                        confirmValueChange = { value ->
                            if (value == SwipeToDismissBoxValue.EndToStart) {
                                onComplete(record)
                                true
                            } else {
                                false
                            }
                        },
                    )
                    SwipeToDismissBox(
                        state = dismissState,
                        enableDismissFromStartToEnd = false,
                        backgroundContent = {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(ProtectGreen, RoundedCornerShape(20.dp)),
                                contentAlignment = Alignment.CenterEnd,
                            ) {
                                Row(
                                    modifier = Modifier.padding(end = 22.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(17.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "已完成",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White,
                                    )
                                }
                            }
                        },
                    ) {
                        InboxCard(record = record, onClick = { if (index >= 0) onOpenDetail(index) })
                    }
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
                if (selected) BrandIndigo else StrokeSoft,
                RoundedCornerShape(50),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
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
            .clickable(onClick = onClick)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(color.copy(alpha = 0.12f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = categoryIcon(record.envelope.categoryHint),
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = record.envelope.title.ifBlank { "无标题通知" },
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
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
                    cardPills(record).forEachIndexed { index, text ->
                        Pill(text = text, color = if (index == 0) color else TextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun AddRecordDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String, DecisionAction, NotificationCategory, String?) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var action by remember { mutableStateOf(DecisionAction.ARCHIVE) }
    var category by remember { mutableStateOf(NotificationCategory.SYSTEM) }
    var custom by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = {
            Text("添加一条通知", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
        },
        text = {
            Column {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    singleLine = true,
                    label = { Text("标题") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    minLines = 2,
                    label = { Text("内容") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                ChipRow(dialogActions, action) { action = it }
                Spacer(Modifier.height(8.dp))
                ChipRow(dialogCategories, category) { category = it }
                if (category == NotificationCategory.SYSTEM) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = custom,
                        onValueChange = { custom = it.take(12) },
                        singleLine = true,
                        label = { Text("自己写一个") },
                        placeholder = { Text("写在卡片上的分类") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(title, content, action, category, custom.takeIf { it.isNotBlank() }) },
                enabled = title.isNotBlank() || content.isNotBlank(),
            ) { Text("添加") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

/** 一排横向可滚动的单选项，添加弹窗的两行标签共用。 */
@Composable
private fun <T> ChipRow(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (value, label) ->
            FilterChip(
                label = label,
                selected = selected == value,
                onClick = { onSelect(value) },
            )
        }
    }
}

/** 第一行：这条通知怎么处理。 */
private val dialogActions = listOf(
    DecisionAction.PROTECT to "保护",
    DecisionAction.ALERT to "提醒",
    DecisionAction.ARCHIVE to "收纳",
)

/** 第二行：这条通知算什么类别；选「其他」可以自己写一个词。 */
private val dialogCategories = listOf(
    NotificationCategory.HUMAN_MESSAGE to "提醒",
    NotificationCategory.LOGISTICS to "物流",
    NotificationCategory.PROMOTION to "促销",
    NotificationCategory.SYSTEM to "其他",
)

internal fun categoryIcon(category: NotificationCategory): ImageVector = when (category) {    NotificationCategory.OTP -> Icons.Filled.Lock
    NotificationCategory.FINANCE -> Icons.Filled.Email
    NotificationCategory.HUMAN_MESSAGE -> Icons.Filled.Face
    NotificationCategory.LOGISTICS -> Icons.Filled.LocationOn
    NotificationCategory.PROMOTION -> Icons.Filled.ShoppingCart
    NotificationCategory.SYSTEM -> Icons.Filled.Settings
    NotificationCategory.UNKNOWN -> Icons.Filled.Notifications
}

private fun timeText(epochMillis: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochMillis))

internal fun actionLabel(action: DecisionAction): String = when (action) {
    DecisionAction.PROTECT -> "保护"
    DecisionAction.ALERT -> "重要提醒"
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
            .padding(horizontal = 9.dp, vertical = 3.dp),
    ) {
        Text(text, fontSize = 10.sp, color = color, fontWeight = FontWeight.Medium)
    }
}

internal fun categoryLabel(category: NotificationCategory): String = when (category) {
    NotificationCategory.OTP -> "验证码"
    NotificationCategory.FINANCE -> "金融"
    NotificationCategory.HUMAN_MESSAGE -> "聊天消息"
    NotificationCategory.LOGISTICS -> "物流"
    NotificationCategory.PROMOTION -> "促销"
    NotificationCategory.SYSTEM -> "系统"
    NotificationCategory.UNKNOWN -> "其他"
}

internal fun appLabel(packageName: String): String = when {
    packageName.contains("tencent.mm") -> "微信"
    packageName.contains("taobao") -> "淘宝"
    packageName.contains("jingdong") || packageName.contains(".jd") -> "京东"
    packageName.contains("alipay") -> "支付宝"
    packageName.contains("meituan") -> "美团"
    packageName.contains("weibo") -> "微博"
    packageName.contains("mms") -> "短信"
    packageName.contains("delivery") || packageName.contains("express") -> "快递"
    packageName.contains("settings") -> "系统设置"
    packageName.contains("demo") || packageName.contains("intent") -> "演示通知"
    else -> packageName.substringAfterLast('.')
}

/** 卡片下沿的标签：手动添加时第一个就是用户自己写的词。 */
private fun cardPills(record: NotificationRecord): List<String> {
    val code = record.decision.reasonCode
    return if (code.startsWith("MANUAL:")) {
        listOf(code.removePrefix("MANUAL:").ifBlank { actionLabel(record.decision.action) }, "手动添加")
    } else {
        listOf(actionLabel(record.decision.action), reasonLabel(code))
    }
}

internal fun reasonLabel(code: String): String = when {
    code.startsWith("MANUAL:") -> code.removePrefix("MANUAL:")
    else -> when (code) {
        "LOCAL_RULE_MATCHED" -> "本地规则"
        "HIGH_RISK" -> "高风险"
        "LOW_CONFIDENCE" -> "把握不大"
        "NO_RULE_MATCHED" -> "默认策略"
        "SAFETY_GUARD" -> "安全保护"
        "OTP_PROTECTED" -> "验证码保护"
        "MANUAL_ADD" -> "手动添加"
        else -> code
    }
}
