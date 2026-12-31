package com.oneeone.intent.feature.health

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneeone.intent.model.AppRunState
import com.oneeone.intent.model.HealthState
import com.oneeone.intent.model.VerificationLevel


private val BrandIndigo: Color
    get() = Color(com.oneeone.intent.feature.common.PaletteFlags.accentArgb)
private val BrandTeal = Color(0xFF0EA08A)
private val AlertOrange = Color(0xFFE8642F)
private val ProtectGreen = Color(0xFF0E9B7E)
private val TextPrimary: Color
    get() = if (com.oneeone.intent.feature.common.PaletteFlags.dark) Color(0xFFEDEFF6) else Color(0xFF161826)
private val TextSecondary: Color
    get() = if (com.oneeone.intent.feature.common.PaletteFlags.dark) Color(0xFF9AA1B4) else Color(0xFF7A8098)
private val DividerSoft: Color
    get() = if (com.oneeone.intent.feature.common.PaletteFlags.dark) Color(0xFF2A2F3C) else Color(0xFFEBEDF5)
private val SurfaceSoft: Color
    get() = if (com.oneeone.intent.feature.common.PaletteFlags.dark) Color(0xFF232733) else Color(0xFFF3F5FA)

/** 卡片底色：夜间换成深灰板。 */
private val CardBg: Color
    get() = if (com.oneeone.intent.feature.common.PaletteFlags.dark) Color(0xFF1B1E28) else Color.White

@Composable
fun HealthScreen(
    healthState: HealthState,
    onToggleProtection: () -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    accessGranted: Boolean = healthState.notificationAccessGranted,
    onOpenPermission: () -> Unit = {},
    modifier: Modifier = Modifier,
    onOpenPostingSettings: (() -> Unit)? = null,
    onReconnect: (() -> Unit)? = null,
) {
    // 授权缺失比暂停更靠前：没授权时能力明细里的「通知访问」就是 false，别照 Fake 报 true
    val state = if (!accessGranted) AppRunState.UNCONFIGURED else healthState.appState
    val running = state == AppRunState.RUNNING || state == AppRunState.DEGRADED
    val protectionEnabled = running || state == AppRunState.DANGER_PAUSED
    val capabilities = listOf(
        "通知访问" to accessGranted,
        "免打扰策略" to healthState.policyAccessGranted,
        "通知发送" to healthState.notificationPostingGranted,
        "监听连接" to (accessGranted && healthState.listenerConnected),
        "系统预静音" to healthState.preSilenceAvailable,
        "代理提醒" to healthState.proxyAlertAvailable,
    )
    val available = capabilities.count { it.second }
    val (verificationTitle, verificationDescription, verificationBadge) = when (healthState.verificationLevel) {
        VerificationLevel.FAKE_ONLY -> Triple(
            "模拟验证",
            "当前结果来自 Fake 能力，只用于验证状态流转",
            "Fake",
        )
        VerificationLevel.EMULATOR_VERIFIED -> Triple(
            "模拟器验证",
            "系统接入已通过模拟器验证，设备差异仍需真机复核",
            "模拟器",
        )
        VerificationLevel.DEVICE_REQUIRED -> Triple(
            "系统 API 探测",
            "已接入 Android 系统状态；由于团队无真机，设备行为仍待验证",
            "待真机",
        )
        VerificationLevel.DEVICE_VERIFIED -> Triple(
            "真机验证",
            "系统权限、监听连接与代理提醒已通过设备验证",
            "已验证",
        )
    }
    val verificationComplete = healthState.verificationLevel == VerificationLevel.DEVICE_VERIFIED
    val missing = buildList {
        if (!accessGranted) add("通知访问")
        if (!healthState.listenerConnected) add("监听连接")
        if (!healthState.notificationPostingGranted) add("通知发送")
        if (!healthState.policyAccessGranted) add("免打扰策略")
        if (!healthState.proxyAlertAvailable) add("代理提醒")
        if (!healthState.preSilenceAvailable) add("系统预静音")
    }
    val nextStepDetail = when {
        !accessGranted -> "未获得通知访问权限。去系统设置勾选 Intent，返回后点「重新检测」。"
        state == AppRunState.READY_PAUSED ->
            if (missing.isEmpty()) "权限已就绪，保护还没有开启。点下方「开启保护」开始收纳通知。"
            else "保护当前已暂停。点下方「开启保护」；另有 ${missing.joinToString("、")} 不可用，可在能力明细查看。"
        state == AppRunState.DANGER_PAUSED || !healthState.listenerConnected ->
            "监听连接已断开，保护已自动暂停。先尝试重连；仍连不上请检查系统通知使用权。"
        state == AppRunState.DEGRADED && !healthState.notificationPostingGranted ->
            "通知发送权限不可用，Intent 无法发布代理提醒。开启权限后，可用一条新通知验证。"
        state == AppRunState.DEGRADED && !healthState.policyAccessGranted ->
            "未获得免打扰策略权限，暂时无法调整系统勿扰设置。点「重新检测」复查系统状态。"
        state == AppRunState.DEGRADED && !healthState.proxyAlertAvailable ->
            "代理提醒不可用。可在下方能力明细里管理代理提醒权限，或点「重新检测」。"
        state == AppRunState.DEGRADED && !healthState.preSilenceAvailable ->
            "系统预静音不可用，部分机型不支持或仍需真机验证；已开启的保护不受影响。"
        state == AppRunState.DEGRADED -> "部分能力暂时不可用，保护仍在运行；逐项处理下面标出的问题。"
        state == AppRunState.RUNNING -> "六项能力全部可用，保护正在运行，保持当前设置即可。"
        else -> "按下方提示补齐能力后，再继续保护。"
    }
    val nextStepActionLabel: String? = when {
        !accessGranted -> "去开权限"
        state == AppRunState.READY_PAUSED -> null
        onReconnect != null && (!healthState.listenerConnected || state == AppRunState.DANGER_PAUSED) -> "尝试重连监听"
        state == AppRunState.DANGER_PAUSED -> "检查通知访问"
        state == AppRunState.DEGRADED && !healthState.notificationPostingGranted && onOpenPostingSettings != null ->
            "去开启通知发送"
        state == AppRunState.DEGRADED && !healthState.policyAccessGranted -> "重新检测"
        else -> null
    }
    val nextStepAction: (() -> Unit)? = when (nextStepActionLabel) {
        "去开权限", "检查通知访问" -> onOpenPermission
        "尝试重连监听" -> onReconnect
        "去开启通知发送" -> onOpenPostingSettings
        "重新检测" -> onRefresh
        else -> null
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(CardBg)
                    .border(1.dp, DividerSoft, CircleShape)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    tint = TextPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Text("运行状态", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp)
                .background(
                    Brush.linearGradient(
                        if (running) listOf(Color(0xFF19B49B), Color(0xFF0A7A66))
                        else listOf(Color(0xFF7E86A0), Color(0xFF5A6076)),
                    ),
                    RoundedCornerShape(20.dp),
                )
                .padding(18.dp),
        ) {
            Column {
                Text(
                    when (state) {
                        AppRunState.UNCONFIGURED -> "未授权"
                        AppRunState.DANGER_PAUSED -> "已自动暂停"
                        AppRunState.DEGRADED -> "降级运行"
                        AppRunState.RUNNING -> "运行正常"
                        AppRunState.READY_PAUSED -> "已暂停"
                    },
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    when (state) {
                        AppRunState.UNCONFIGURED -> "未获得通知访问权限。授权后请手动开启保护。"
                        AppRunState.DANGER_PAUSED -> "监听服务已断开，连接恢复后继续保护。"
                        else -> "可用能力 $available / ${capabilities.size}"
                    },
                    fontSize = 13.sp,
                    color = Color.White.copy(alpha = 0.9f),
                )
                if (state != AppRunState.UNCONFIGURED) {
                    Spacer(Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .background(Color.White.copy(alpha = 0.24f), RoundedCornerShape(50)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(available.toFloat() / capabilities.size)
                                .height(6.dp)
                                .background(Color.White, RoundedCornerShape(50)),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .background(CardBg, RoundedCornerShape(16.dp))
                .border(1.dp, DividerSoft, RoundedCornerShape(16.dp))
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("下一步", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (state == AppRunState.RUNNING) "无需处理" else "先做这件事",
                    fontSize = 11.sp,
                    color = TextSecondary,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(nextStepDetail, fontSize = 13.sp, lineHeight = 19.sp, color = TextPrimary)
            if (nextStepActionLabel != null && nextStepAction != null) {
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(BrandIndigo)
                        .clickable(onClick = nextStepAction)
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                ) {
                    Text(
                        nextStepActionLabel,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Text(
            "能力明细",
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        Spacer(Modifier.height(8.dp))

        val capabilityHints = mapOf(
            "通知访问" to "去系统设置勾选 Intent",
            "免打扰策略" to "重新检测或检查系统设置",
            "通知发送" to "去系统设置允许发送通知",
            "监听连接" to "尝试重连监听",
            "系统预静音" to "当前设备或系统暂不支持",
            "代理提醒" to if (healthState.notificationPostingGranted) {
                "检查系统通知设置中的代理提醒通道"
            } else {
                "需先开启通知发送权限"
            },
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .background(CardBg, RoundedCornerShape(16.dp))
                .border(1.dp, DividerSoft, RoundedCornerShape(16.dp))
                .padding(horizontal = 16.dp, vertical = 6.dp),
        ) {
            capabilities.forEach { (label, ok) ->
                CapabilityRow(label = label, available = ok, hint = if (ok) null else capabilityHints[label])
            }
            if (!healthState.proxyAlertAvailable && onOpenPostingSettings != null) {
                TextButton(onClick = onOpenPostingSettings) {
                    Text("管理代理提醒权限")
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .background(SurfaceSoft, RoundedCornerShape(14.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(verificationTitle, fontSize = 13.sp, color = TextPrimary)
                Spacer(Modifier.height(3.dp))
                Text(
                    verificationDescription,
                    fontSize = 11.sp,
                    color = TextSecondary,
                )
            }
            Text(
                verificationBadge,
                fontSize = 11.sp,
                color = if (verificationComplete) ProtectGreen else AlertOrange,
                fontWeight = FontWeight.Medium,
            )
        }

        if (healthState.limitations.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .background(SurfaceSoft, RoundedCornerShape(16.dp))
                    .padding(16.dp),
            ) {
                Text("已知限制", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = TextPrimary)
                Spacer(Modifier.height(6.dp))
                healthState.limitations.forEach { limitation ->
                    Text("· $limitation", fontSize = 12.sp, color = AlertOrange)
                    Spacer(Modifier.height(3.dp))
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            Button(
                onClick = onRefresh,
                modifier = Modifier.fillMaxWidth().height(46.dp),
                colors = ButtonDefaults.buttonColors(containerColor = BrandIndigo),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("重新检测", fontSize = 14.sp)
            }
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = onToggleProtection,
                enabled = accessGranted,
                modifier = Modifier.fillMaxWidth().height(46.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (protectionEnabled) Color.White else BrandTeal,
                    contentColor = if (protectionEnabled) BrandIndigo else Color.White,
                ),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(if (protectionEnabled) "暂停保护" else "开启保护", fontSize = 14.sp)
            }
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun CapabilityRow(label: String, available: Boolean, hint: String? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, fontSize = 13.sp, color = TextPrimary)
            if (!available && hint != null) {
                Spacer(Modifier.height(2.dp))
                Text(hint, fontSize = 11.sp, color = TextSecondary)
            }
        }
        Spacer(Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .background(
                    if (available) ProtectGreen.copy(alpha = 0.10f) else AlertOrange.copy(alpha = 0.10f),
                    RoundedCornerShape(50),
                )
                .padding(horizontal = 10.dp, vertical = 3.dp),
        ) {
            Text(
                if (available) "可用" else "不可用",
                fontSize = 11.sp,
                color = if (available) ProtectGreen else AlertOrange,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}


