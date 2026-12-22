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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneeone.intent.model.DayOfWeek
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.RuleDraft
import com.oneeone.intent.model.RuleExceptions
import com.oneeone.intent.model.TimeWindow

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
private val SurfaceSoft: Color
    get() = if (com.oneeone.intent.feature.common.PaletteFlags.dark) Color(0xFF232733) else Color(0xFFF3F5FA)

private val examples = listOf(
    "把电商促销通知都收起来，不要响",
    "家人和同事的消息一定要提醒我",
    "晚上十一点以后除了验证码都别提醒",
)

@Composable
fun RuleCreateScreen(
    draft: RuleDraft?,
    compiling: Boolean,
    saving: Boolean = false,
    errorMessage: String? = null,
    errorRetryable: Boolean = false,
    saveErrorMessage: String? = null,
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
    var saveRequested by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(prefill) {
        if (!prefill.isNullOrBlank()) {
            text = prefill
            step = 1
        }
    }

    LaunchedEffect(draft, saving, saveRequested) {
        when {
            draft != null -> step = 2
            saveRequested && !saving -> {
                saveRequested = false
                step = 3
            }
        }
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
                    errorMessage = errorMessage,
                    errorRetryable = errorRetryable,
                    onPropose = { onPropose(text) },
                )
                2 -> StepTwo(
                    draft = draft,
                    saving = saving,
                    errorMessage = saveErrorMessage,
                    onSave = { updated ->
                        savedName = updated.name
                        saveRequested = true
                        onSave(updated)
                    },
                    onDiscard = {
                        saveRequested = false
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
    errorMessage: String?,
    errorRetryable: Boolean,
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
        // 生成中锁住输入：草稿是按这句话算出来的，中途改字会让确认页和原话对不上
        enabled = !compiling,
    )
    Spacer(Modifier.height(14.dp))
    Text("常见说法", fontSize = 12.sp, color = TextSecondary)
    Spacer(Modifier.height(8.dp))
    examples.forEach { example ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
                .background(CardBg, RoundedCornerShape(12.dp))
                .border(1.dp, DividerSoft, RoundedCornerShape(12.dp))
                .clickable(enabled = !compiling) { onTextChange(example) }
                .padding(12.dp),
        ) {
            Text(example, fontSize = 13.sp, color = TextPrimary)
        }
    }
    if (errorMessage != null) {
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = errorMessage,
                fontSize = 12.sp,
                color = AlertOrange,
                modifier = Modifier.weight(1f),
            )
            // 只有「换个时候再试就好」的失败才给重试，登录失效之类重试也没用
            if (errorRetryable && !compiling) {
                TextButton(onClick = onPropose) {
                    Text("重试", fontSize = 13.sp, color = BrandIndigo)
                }
            }
        }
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
    saving: Boolean,
    errorMessage: String?,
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
    var showApps by remember { mutableStateOf(false) }
    var packages by remember(draft) { mutableStateOf(draft.packageNames) }
    var customCategory by remember { mutableStateOf("") }
    var name by remember(draft) { mutableStateOf(draft?.name ?: "") }
    // 草案里的关键词、时段和例外都要能看见、能改：模型说了什么，用户就得在确认前核对到。
    var keywords by remember(draft) { mutableStateOf(draft.keywords) }
    var timeWindow by remember(draft) { mutableStateOf(draft.timeWindow) }
    var showKeywordInput by remember { mutableStateOf(false) }
    var showTimeWindow by remember { mutableStateOf(false) }

    Text("确认草稿", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
    Spacer(Modifier.height(6.dp))
    Text("规则必须经你确认后才会保存", fontSize = 13.sp, color = TextSecondary)
    Spacer(Modifier.height(10.dp))
    // 一句话先讲清这条规则会怎么干活，下面的字段都是给这句话改条件用的
    Text(
        text = ruleExplanation(
            keywords = keywords,
            categories = selectedCategories,
            packageNames = packages,
            window = timeWindow,
            exceptions = draft.exceptions,
            action = selectedAction,
        ),
        fontSize = 13.sp,
        lineHeight = 20.sp,
        color = TextPrimary,
        modifier = Modifier
            .fillMaxWidth()
            .background(BrandIndigo.copy(alpha = 0.06f), RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    )
    Spacer(Modifier.height(16.dp))

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CardBg, RoundedCornerShape(16.dp))
            .border(1.dp, DividerSoft, RoundedCornerShape(16.dp))
            .padding(16.dp),
    ) {
        // 规则自己写名字，不再用模板套
        Text("规则名字", fontSize = 12.sp, color = TextSecondary)
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(16) },
            singleLine = true,
            placeholder = { Text("给这条规则起个名字", color = TextSecondary) },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(14.dp))
        Text("分类", fontSize = 12.sp, color = TextSecondary)
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NotificationCategory.entries.forEach { category ->
                val checked = category in selectedCategories
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (checked) BrandIndigo else SurfaceSoft)
                        .border(1.dp, if (checked) BrandIndigo else DividerSoft, RoundedCornerShape(50))
                        .clickable {
                            selectedCategories = if (checked) {
                                selectedCategories - category
                            } else {
                                selectedCategories + category
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        categoryName(category),
                        fontSize = 12.sp,
                        color = if (checked) Color.White else TextPrimary,
                    )
                }
            }
        }
        if (NotificationCategory.UNKNOWN in selectedCategories) {
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = customCategory,
                onValueChange = { customCategory = it.take(12) },
                singleLine = true,
                label = { Text("自己写一个分类") },
                placeholder = { Text("比如：政务通知", color = TextSecondary) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("关键词", fontSize = 12.sp, color = TextSecondary)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { showKeywordInput = true }) {
                Text("＋ 添加", fontSize = 12.sp, color = BrandIndigo)
            }
        }
        if (keywords.isEmpty()) {
            Text("未指定关键词，只按分类和应用匹配", fontSize = 12.sp, color = TextSecondary)
        } else {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                keywords.forEach { keyword ->
                    EditableChip(text = "$keyword ✕") { keywords = keywords - keyword }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { showTimeWindow = true }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("生效时段", fontSize = 12.sp, color = TextSecondary)
            Spacer(Modifier.weight(1f))
            Text(
                text = timeWindow?.let(::timeWindowSummary) ?: "不限时段",
                fontSize = 12.sp,
                color = if (timeWindow == null) TextSecondary else BrandIndigo,
            )
        }

        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("例外（命中就放行）", fontSize = 12.sp, color = TextSecondary)
            Spacer(Modifier.weight(1f))
            Text(
                text = if (draft.exceptions.isEmpty) "无" else exceptionsSummary(draft.exceptions),
                fontSize = 12.sp,
                color = if (draft.exceptions.isEmpty) TextSecondary else TextPrimary,
            )
        }

        Spacer(Modifier.height(12.dp))
        // 适用应用做成一个框，点开选；以后接应用授权后直接读系统清单
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(SurfaceSoft)
                .border(1.dp, DividerSoft, RoundedCornerShape(14.dp))
                .clickable { showApps = true }
                .padding(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("适用应用", fontSize = 12.sp, color = TextSecondary)
                Text(
                    text = if (packages.isEmpty()) "全部应用" else "已选 ${packages.size} 个",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = BrandIndigo,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (packages.isEmpty()) {
                    "点这里选要管的 App"
                } else {
                    packages.joinToString(" / ") { appName(it) }
                },
                fontSize = 12.sp,
                color = TextPrimary,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "以后接入应用授权，这里直接列出你授权过的应用",
                fontSize = 11.sp,
                color = TextSecondary,
            )
        }

        Spacer(Modifier.height(12.dp))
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
                            .background(SurfaceSoft, RoundedCornerShape(10.dp))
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
    if (errorMessage != null) {
        Text(
            text = errorMessage,
            fontSize = 12.sp,
            color = AlertOrange,
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
        )
    }
    Button(
        onClick = {
            onSave(
                draft.copy(
                    name = name.trim().ifBlank { draft.name },
                    action = selectedAction,
                    categories = selectedCategories,
                    packageNames = packages,
                    keywords = (
                        keywords +
                            listOfNotNull(customCategory.trim().takeIf { it.isNotEmpty() })
                        ).toSet(),
                    priority = (priorityText.toIntOrNull() ?: draft.priority).coerceIn(0, 100),
                    timeWindow = timeWindow,
                ),
            )
        },
        enabled = !saving,
        modifier = Modifier.fillMaxWidth().height(48.dp),
        colors = ButtonDefaults.buttonColors(containerColor = BrandTeal),
        shape = RoundedCornerShape(14.dp),
    ) {
        Text(if (saving) "正在保存…" else "确认并保存", fontSize = 15.sp)
    }
    Spacer(Modifier.height(8.dp))
    TextButton(onClick = onDiscard, enabled = !saving, modifier = Modifier.fillMaxWidth()) {
        Text("重新描述", fontSize = 13.sp, color = TextSecondary)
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
                        "现在只有演示用的应用；接入应用授权后，这里会直接列出系统里装的应用",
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

    if (showKeywordInput) {
        var input by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showKeywordInput = false },
            title = { Text("加一个关键词", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it.take(12) },
                    singleLine = true,
                    placeholder = { Text("比如：优惠券", color = TextSecondary) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val value = input.trim()
                        if (value.isNotEmpty()) keywords = keywords + value
                        input = ""
                        showKeywordInput = false
                    },
                ) {
                    Text("添加", color = BrandIndigo)
                }
            },
            dismissButton = {
                TextButton(onClick = { showKeywordInput = false }) {
                    Text("取消", color = TextSecondary)
                }
            },
        )
    }

    if (showTimeWindow) {
        var startText by remember(timeWindow) {
            mutableStateOf(timeWindow?.let { minuteLabel(it.startMinute) } ?: "23:00")
        }
        var endText by remember(timeWindow) {
            mutableStateOf(timeWindow?.let { minuteLabel(it.endMinute) } ?: "07:00")
        }
        var days by remember(timeWindow) { mutableStateOf(timeWindow?.days.orEmpty()) }
        val start = parseMinute(startText)
        val end = parseMinute(endText)
        val valid = start != null && end != null && start != end
        AlertDialog(
            onDismissRequest = { showTimeWindow = false },
            title = { Text("生效时段", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TimeField(value = startText, label = "开始", onChange = { startText = it })
                        TimeField(value = endText, label = "结束", onChange = { endText = it })
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("适用哪天", fontSize = 12.sp, color = TextSecondary)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DayOfWeek.entries.forEach { day ->
                            val checked = day in days
                            EditableChip(
                                text = dayLabel(day),
                                selected = checked,
                            ) { days = if (checked) days - day else days + day }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = if (valid) {
                            "不在这个时段的通知不改变处理结果，原样放行"
                        } else {
                            "写成 08:00 这样的格式，开始和结束不能相同"
                        },
                        fontSize = 11.sp,
                        color = if (valid) TextSecondary else AlertOrange,
                        lineHeight = 16.sp,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (start != null && end != null) {
                            timeWindow = TimeWindow(startMinute = start, endMinute = end, days = days)
                        }
                        showTimeWindow = false
                    },
                ) {
                    Text("完成", color = if (valid) BrandIndigo else TextSecondary)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        timeWindow = null
                        showTimeWindow = false
                    },
                ) {
                    Text("不限时段", color = TextSecondary)
                }
            },
        )
    }
}

/** 可点的圆角小标签：关键词和星期都用它。 */
@Composable
private fun EditableChip(
    text: String,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) BrandIndigo else SurfaceSoft)
            .border(1.dp, if (selected) BrandIndigo else DividerSoft, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            color = if (selected) Color.White else TextPrimary,
        )
    }
}

@Composable
private fun TimeField(
    value: String,
    label: String,
    onChange: (String) -> Unit,
) {
    Column {
        Text(label, fontSize = 12.sp, color = TextSecondary)
        Spacer(Modifier.height(6.dp))
        BasicTextField(
            value = value,
            onValueChange = { raw ->
                // 只留数字和冒号，最多 "23:59"
                onChange(raw.filter { it.isDigit() || it == ':' }.take(5))
            },
            singleLine = true,
            textStyle = TextStyle(
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
            ),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            modifier = Modifier.width(96.dp),
            decorationBox = { innerTextField ->
                Box(
                    modifier = Modifier
                        .background(SurfaceSoft, RoundedCornerShape(10.dp))
                        .border(1.dp, DividerSoft, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) { innerTextField() }
            },
        )
    }
}

/** 分钟数 → "08:30"，用于回填输入框和展示摘要。 */
private fun minuteLabel(minute: Int): String =
    "${(minute / 60).toString().padStart(2, '0')}:${(minute % 60).toString().padStart(2, '0')}"

/** "08:30" → 分钟数；格式不对返回 null，调用方据此拦住无效时段。 */
internal fun parseMinute(text: String): Int? {
    val parts = text.trim().split(":")
    if (parts.size != 2) return null
    val hour = parts[0].toIntOrNull() ?: return null
    val minute = parts[1].toIntOrNull() ?: return null
    if (hour !in 0..23 || minute !in 0..59 || parts[1].length != 2) return null
    return hour * 60 + minute
}

private fun dayLabel(day: DayOfWeek): String = when (day) {
    DayOfWeek.MONDAY -> "一"
    DayOfWeek.TUESDAY -> "二"
    DayOfWeek.WEDNESDAY -> "三"
    DayOfWeek.THURSDAY -> "四"
    DayOfWeek.FRIDAY -> "五"
    DayOfWeek.SATURDAY -> "六"
    DayOfWeek.SUNDAY -> "日"
}

internal fun timeWindowSummary(window: TimeWindow): String {
    val range = "${minuteLabel(window.startMinute)}-${minuteLabel(window.endMinute)}"
    if (window.days.isEmpty() || window.days.size == DayOfWeek.entries.size) return "每天 $range"
    val ordered = window.days.sortedBy { it.ordinal }
    val contiguous = ordered.withIndex().all { (index, day) ->
        index == 0 || day.ordinal == ordered[index - 1].ordinal + 1
    }
    val label = if (contiguous && ordered.size >= 3) {
        "周${dayLabel(ordered.first())}至周${dayLabel(ordered.last())}"
    } else {
        ordered.joinToString("、") { "周${dayLabel(it)}" }
    }
    return "$label $range"
}

internal fun exceptionsSummary(exceptions: RuleExceptions): String = buildList {
    if (exceptions.packageNames.isNotEmpty()) add("排除 ${exceptions.packageNames.size} 个应用")
    if (exceptions.keywords.isNotEmpty()) add("排除关键词 ${exceptions.keywords.joinToString("、")}")
    if (exceptions.categories.isNotEmpty()) add("排除 ${exceptions.categories.size} 个分类")
    if (exceptions.titleKeywords.isNotEmpty()) add("排除标题 ${exceptions.titleKeywords.joinToString("、")}")
}.joinToString("；")

/**
 * 把确认页上的当前草稿翻成一句人话：管哪些应用、什么条件、怎么处理、什么时候生效。
 * 字段一改这句就跟着变，用户不用自己在脑子里拼一遍。
 */
internal fun ruleExplanation(
    keywords: Collection<String>,
    categories: Set<NotificationCategory>,
    packageNames: Collection<String>,
    window: TimeWindow?,
    exceptions: RuleExceptions,
    action: DecisionAction,
): String {
    val scope = if (packageNames.isEmpty()) "所有应用" else "选中的 ${packageNames.size} 个应用"
    val trigger = when {
        keywords.isNotEmpty() -> "收到含「${keywords.joinToString("、")}」的通知"
        categories.isNotEmpty() -> "收到${categories.joinToString("、") { categoryName(it) }}类通知"
        else -> "收到通知"
    }
    val handling = when (action) {
        DecisionAction.PROTECT -> "直接放行、照常提醒你"
        DecisionAction.ALERT -> "提醒你看一眼"
        DecisionAction.SILENCE -> "静默处理、不打扰你"
        DecisionAction.ARCHIVE -> "收进收纳箱、不打扰你"
        DecisionAction.DEFER -> "先攒着、稍后一起给你"
    }
    return buildString {
        append("$scope，${trigger}时$handling。")
        append("生效时段 ${window?.let { timeWindowSummary(it) } ?: "全天"}")
        val exceptionsText = exceptionsSummary(exceptions)
        if (exceptionsText.isNotEmpty()) append("；$exceptionsText 的除外")
        append("。")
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
