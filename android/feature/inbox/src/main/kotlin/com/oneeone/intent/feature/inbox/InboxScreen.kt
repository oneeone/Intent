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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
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
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneeone.intent.data.NotificationRecord
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.feature.common.LocalDay
import com.oneeone.intent.model.NotificationCategory
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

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

private enum class InboxFilter(val label: String) {
    ALL("全部"),
    PROTECT("保护"),
    ALERT("提醒"),
    SILENT("收纳");

    /** 这条通知算不算当前这一类。 */
    fun matches(record: NotificationRecord): Boolean = when (this) {
        ALL -> true
        PROTECT -> record.decision.action == DecisionAction.PROTECT
        ALERT -> record.decision.action == DecisionAction.ALERT
        SILENT -> record.decision.action == DecisionAction.SILENCE ||
            record.decision.action == DecisionAction.ARCHIVE
    }
}

/** 选择弹窗里的一行：key 为 null 表示「不限」。 */
private data class PickerItem(val key: String?, val label: String, val count: Int)

@Composable
fun InboxScreen(
    records: List<NotificationRecord>,
    onOpenDetail: (Int) -> Unit,
    onComplete: (NotificationRecord) -> Unit,
    onAdd: (String, String, DecisionAction, NotificationCategory, String?) -> Unit = { _, _, _, _, _ -> },
    onClearAll: () -> Unit = {},
    modifier: Modifier = Modifier,
    completedAt: Map<String, Long> = emptyMap(),
    onAnchor: (String, androidx.compose.ui.geometry.Rect) -> Unit = { _, _ -> },
) {
    var filter by remember { mutableStateOf(InboxFilter.ALL) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showAppPicker by remember { mutableStateOf(false) }
    var showActionPicker by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    // 选中的某一天（本机自然日零点毫秒），null 表示不按日期筛
    var pickedDate by remember { mutableStateOf<Long?>(null) }
    // 选中的应用包名，null 表示全部应用
    var pickedApp by remember { mutableStateOf<String?>(null) }

    // 可供选择的日期：有通知进来的那些天，最近的在前
    val dayOptions = remember(records, completedAt) {
        val days = records.map { it.envelope.postedAtEpochMillis } + completedAt.values
        days.map { localDayStartOf(it) }.distinct().sortedDescending()
    }

    // 可供选择的应用：包名 + 条数，按条数从多到少
    val appItems = remember(records) {
        records.groupingBy { it.envelope.packageName }.eachCount()
            .map { (pkg, count) -> PickerItem(key = pkg, label = appLabel(pkg), count = count) }
            .sortedByDescending { it.count }
    }

    // 处理结果的四个选项，各自当前有多少条
    val actionItems = InboxFilter.entries.map { item ->
        PickerItem(
            key = item.takeIf { it != InboxFilter.ALL }?.name,
            label = item.label,
            count = records.count { item.matches(it) },
        )
    }

    // 三层收窄：处理结果 → 应用 → 日期，一次过滤完，别层层 let 嵌套
    val pickedDayKey = pickedDate?.let { dayKey(it) }
    val filtered = records
        .filter { filter.matches(it) }
        .filter { pickedApp == null || it.envelope.packageName == pickedApp }
        .filter { pickedDayKey == null || dayKey(it.envelope.postedAtEpochMillis) == pickedDayKey }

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
            Spacer(Modifier.weight(1f))
            // 日期属于「看哪一段时间的通知」，与上面的分类筛选不是一类，单独放标题行
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (pickedDate != null) BrandIndigo.copy(alpha = 0.10f) else Color.Transparent,
                    )
                    .clickable { showDatePicker = true }
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.DateRange,
                    contentDescription = null,
                    tint = if (pickedDate != null) BrandIndigo else TextSecondary,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = pickedDate?.let { shortDay(it) } ?: "日期",
                    fontSize = 12.sp,
                    fontWeight = if (pickedDate != null) FontWeight.Medium else FontWeight.Normal,
                    color = if (pickedDate != null) BrandIndigo else TextSecondary,
                )
            }
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .onGloballyPositioned { onAnchor("inbox.add", it.boundsInRoot()) }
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

        if (showDatePicker) {
            InboxDatePickerDialog(
                initialDay = pickedDate,
                markedDays = dayOptions.map { dayKey(it) }.toSet(),
                onDismiss = { showDatePicker = false },
                onClear = {
                    pickedDate = null
                    showDatePicker = false
                },
                onPick = {
                    pickedDate = it
                    showDatePicker = false
                },
            )
        }

        if (showAppPicker) {
            PickerDialog(
                title = "按应用查看",
                items = listOf(PickerItem(null, "全部应用", records.size)) + appItems,
                pickedKey = pickedApp,
                onDismiss = { showAppPicker = false },
                onPick = { pickedApp = it; showAppPicker = false },
            )
        }

        if (showActionPicker) {
            PickerDialog(
                title = "按处理结果查看",
                items = actionItems,
                pickedKey = filter.takeIf { it != InboxFilter.ALL }?.name,
                onDismiss = { showActionPicker = false },
                onPick = { key ->
                    filter = key?.let(InboxFilter::valueOf) ?: InboxFilter.ALL
                    showActionPicker = false
                },
            )
        }

        if (showClearConfirm) {
            AlertDialog(
                onDismissRequest = { showClearConfirm = false },
                title = {
                    Text("清空收纳箱", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                },
                text = {
                    Text(
                        "会删除全部 ${records.size} 条通知连同判断记录，删了找不回来；规则本身不受影响。",
                        fontSize = 13.sp,
                        color = TextSecondary,
                        lineHeight = 20.sp,
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onClearAll()
                            pickedApp = null
                            pickedDate = null
                            filter = InboxFilter.ALL
                            showClearConfirm = false
                        },
                    ) { Text("清空", color = AlertOrange) }
                },
                dismissButton = {
                    TextButton(onClick = { showClearConfirm = false }) { Text("取消", color = TextSecondary) }
                },
            )
        }

        Row(
            modifier = Modifier
                .onGloballyPositioned { onAnchor("inbox.filters", it.boundsInRoot()) }
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // 应用放在最前：先定看哪个应用，再看处理结果
            FilterChip(
                label = pickedApp?.let { appLabel(it) } ?: "应用",
                selected = pickedApp != null,
                onClick = { showAppPicker = true },
                dropdown = true,
            )
            // 处理结果收进一个入口：按钮上就是当前这一类，点开再选
            FilterChip(
                label = filter.label,
                selected = filter != InboxFilter.ALL,
                onClick = { showActionPicker = true },
                dropdown = true,
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .border(1.dp, StrokeSoft, RoundedCornerShape(50))
                    .clickable { showClearConfirm = true }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text("清空", fontSize = 12.sp, color = AlertOrange, fontWeight = FontWeight.Medium)
            }
        }

        if (filtered.isEmpty()) {
            // 一条都没有，和「筛掉了」不是一回事：前者要引导去开保护，后者要说清是筛没了
            val narrowed = filter != InboxFilter.ALL || pickedApp != null || pickedDate != null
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
                Text(
                    text = if (narrowed) "这个筛选下没有通知" else "这里还没有通知",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (narrowed) "换个应用、结果或日期再试试" else "被裁决过的通知会按结果归档到这里",
                    fontSize = 12.sp,
                    color = TextSecondary,
                )
                if (narrowed) {
                    Spacer(Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .border(1.dp, StrokeSoft, RoundedCornerShape(50))
                            .clickable {
                                filter = InboxFilter.ALL
                                pickedApp = null
                                pickedDate = null
                            }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Text("看全部", fontSize = 12.sp, color = BrandIndigo, fontWeight = FontWeight.Medium)
                    }
                }
            }
        } else {
            // 按自然日分段：不同日期进来的通知各自归组，不混在一条流水里
            val dayGroups = filtered.groupBy { dayKey(it.envelope.postedAtEpochMillis) }
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                dayGroups.forEach { (_, dayRecords) ->
                    item(key = "day-${dayRecords.first().envelope.notificationKey}") {
                        val dayMillis = dayRecords.first().envelope.postedAtEpochMillis
                        val key = dayKey(dayMillis)
                        val doneCount = completedAt.values.count { dayKey(it) == key }
                        val totalCount = records.count { dayKey(it.envelope.postedAtEpochMillis) == key } + doneCount
                        DayHeader(
                            // 按日期筛的时候直接写日期，别一处处「今天/昨天」混着来
                            label = if (pickedDate != null) shortDay(dayMillis) else dayLabel(dayMillis),
                            total = totalCount,
                            done = doneCount,
                        )
                    }
                    itemsIndexed(dayRecords, key = { _, record -> record.envelope.notificationKey }) { _, record ->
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
}

@Composable
private fun DayHeader(label: String, total: Int, done: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextSecondary)
        Spacer(Modifier.width(6.dp))
        Text("共 $total 条", fontSize = 11.sp, color = TextSecondary.copy(alpha = 0.75f))
        if (done > 0) {
            Text(" · ", fontSize = 11.sp, color = TextSecondary.copy(alpha = 0.75f))
            Text("已处理 $done 条", fontSize = 11.sp, color = TextSecondary.copy(alpha = 0.75f))
        }
    }
}

/** 中文日历选择：选过去的某一天查看那天的通知。 */
@Composable
private fun InboxDatePickerDialog(
    initialDay: Long?,
    markedDays: Set<String>,
    onDismiss: () -> Unit,
    onClear: () -> Unit,
    onPick: (Long) -> Unit,
) {
    val todayStart = localDayStartOf(System.currentTimeMillis())
    var anchor by remember {
        mutableStateOf(localDayStartOf(initialDay ?: System.currentTimeMillis()))
    }
    val monthCal = remember(anchor) { Calendar.getInstance().apply { timeInMillis = anchor } }
    val year = monthCal.get(Calendar.YEAR)
    val monthIndex = monthCal.get(Calendar.MONTH)
    val leading = Calendar.getInstance().apply {
        clear()
        set(year, monthIndex, 1)
    }.get(Calendar.DAY_OF_WEEK) - 1
    val dayCount = monthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val cells = buildList<Int?> {
        repeat(leading) { add(null) }
        for (day in 1..dayCount) add(day)
        while (size % 7 != 0) add(null)
    }
    val thisMonthStart = localMonthStartOf(System.currentTimeMillis())
    val canGoNext = anchor < thisMonthStart

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onClear) {
                Text("看全部", color = BrandIndigo)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = TextSecondary)
            }
        },
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .clickable {
                            anchor = shiftMonth(anchor, -1)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("‹", fontSize = 20.sp, color = TextSecondary)
                }
                Text(
                    text = "${year}年${monthIndex + 1}月",
                    modifier = Modifier.weight(1f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    textAlign = TextAlign.Center,
                )
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .then(if (canGoNext) Modifier.clickable { anchor = shiftMonth(anchor, 1) } else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "›",
                        fontSize = 20.sp,
                        color = if (canGoNext) TextSecondary else TextSecondary.copy(alpha = 0.3f),
                    )
                }
            }
        },
        text = {
            Column {
                Row(modifier = Modifier.fillMaxWidth()) {
                    listOf("日", "一", "二", "三", "四", "五", "六").forEach { label ->
                        Text(
                            text = label,
                            modifier = Modifier.weight(1f),
                            fontSize = 11.sp,
                            color = TextSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                cells.chunked(7).forEach { week ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        week.forEach { day ->
                            Box(
                                modifier = Modifier.weight(1f).height(42.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (day != null) {
                                    val dayStart = Calendar.getInstance().apply {
                                        clear()
                                        set(year, monthIndex, day)
                                    }.timeInMillis
                                    val enabled = dayStart <= todayStart
                                    val selected = initialDay != null && dayKey(dayStart) == dayKey(initialDay)
                                    val isToday = dayStart == todayStart
                                    val marked = dayKey(dayStart) in markedDays
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .then(
                                                when {
                                                    selected -> Modifier.background(BrandIndigo)
                                                    isToday -> Modifier.border(1.dp, BrandIndigo, CircleShape)
                                                    else -> Modifier
                                                },
                                            )
                                            .then(
                                                if (enabled) Modifier.clickable { onPick(dayStart) } else Modifier,
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "$day",
                                            fontSize = 13.sp,
                                            color = when {
                                                selected -> Color.White
                                                enabled -> TextPrimary
                                                else -> TextSecondary.copy(alpha = 0.35f)
                                            },
                                            fontWeight = if (selected || isToday) FontWeight.SemiBold else FontWeight.Normal,
                                        )
                                        if (marked && !selected) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomCenter)
                                                    .padding(bottom = 4.dp)
                                                    .size(4.dp)
                                                    .clip(CircleShape)
                                                    .background(BrandIndigo.copy(alpha = 0.65f)),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
    )
}

/** 本月第一天零点。 */
private fun localMonthStartOf(localMillis: Long): Long {
    val cal = Calendar.getInstance().apply { timeInMillis = localMillis }
    return Calendar.getInstance().apply {
        clear()
        set(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), 1)
    }.timeInMillis
}

/** 按月前后移动，落在目标月第一天。 */
private fun shiftMonth(monthStart: Long, delta: Int): Long {
    val cal = Calendar.getInstance().apply { timeInMillis = monthStart }
    return Calendar.getInstance().apply {
        clear()
        set(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + delta, 1)
    }.timeInMillis
}

/** 通用的单选弹窗：应用、处理结果两处共用，key 为 null 表示「不限」。 */
@Composable
private fun PickerDialog(
    title: String,
    items: List<PickerItem>,
    pickedKey: String?,
    onDismiss: () -> Unit,
    onPick: (String?) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
        },
        text = {
            Column(modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                items.forEach { item ->
                    PickerRow(
                        label = item.label,
                        count = item.count,
                        selected = pickedKey == item.key,
                    ) { onPick(item.key) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = TextSecondary) }
        },
    )
}

@Composable
private fun PickerRow(label: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) BrandIndigo else TextPrimary,
            modifier = Modifier.weight(1f),
            maxLines = 1,
        )
        Text("$count 条", fontSize = 12.sp, color = TextSecondary)
        Spacer(Modifier.width(8.dp))
        Text(
            text = if (selected) "✓" else "",
            fontSize = 13.sp,
            color = BrandIndigo,
            modifier = Modifier.width(14.dp),
        )
    }
}

@Composable
private fun FilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    accent: Color = BrandIndigo,
    dropdown: Boolean = false,
) {
    Box(
        modifier = Modifier
            .background(
                if (selected) accent else CardBg,
                RoundedCornerShape(50),
            )
            .border(
                1.dp,
                if (selected) accent else StrokeSoft,
                RoundedCornerShape(50),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                fontSize = 12.sp,
                color = if (selected) Color.White else TextSecondary,
                fontWeight = FontWeight.Medium,
            )
            // 下拉箭头提示这个按钮点开还有选项
            if (dropdown) {
                Spacer(Modifier.width(2.dp))
                Icon(
                    Icons.Filled.ArrowDropDown,
                    contentDescription = null,
                    tint = if (selected) Color.White else TextSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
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
            .background(CardBg, RoundedCornerShape(20.dp))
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
                        text = appLabel(record.envelope.packageName),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = color,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(timeText(record.envelope.postedAtEpochMillis), fontSize = 10.sp, color = TextSecondary)
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = record.envelope.title.ifBlank { "无标题通知" },
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    maxLines = 1,
                )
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

/** 自然日分组的键；口径统一走 LocalDay，和「今天几条」的统计对得上。 */
private fun dayKey(epochMillis: Long): String = LocalDay.keyOf(epochMillis)

/** 分组标题：今天 / 昨天 / 具体日期。 */
private fun dayLabel(epochMillis: Long): String {
    val target = Calendar.getInstance().apply { timeInMillis = epochMillis }
    val today = Calendar.getInstance()
    val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    fun sameDay(a: Calendar, b: Calendar) =
        a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    val monthDay = "${target.get(Calendar.MONTH) + 1}月${target.get(Calendar.DAY_OF_MONTH)}日"
    return when {
        sameDay(target, today) -> "今天"
        sameDay(target, yesterday) -> "昨天"
        target.get(Calendar.YEAR) == today.get(Calendar.YEAR) -> monthDay
        else -> "${target.get(Calendar.YEAR)}年$monthDay"
    }
}

/** 筛选按钮上的日期，如「12月5日」。 */
private fun shortDay(localMillis: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = localMillis }
    return "${cal.get(Calendar.MONTH) + 1}月${cal.get(Calendar.DAY_OF_MONTH)}日"
}

/** 本机某一天零点的毫秒值，用于日期比较。 */
private fun localDayStartOf(localMillis: Long): Long = LocalDay.startOf(localMillis)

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
    packageName.contains("chat") -> "聊天"
    packageName.contains("shop") -> "购物"
    packageName.contains("bank") -> "银行"
    packageName.contains("security") -> "安全验证"
    packageName.contains(".manual") -> "手动添加"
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

/** 卡片上的原因标签，统一走 ReasonText 的映射；没有对应文案时回落到原码。 */
internal fun reasonLabel(code: String): String = reasonTag(code) ?: code
