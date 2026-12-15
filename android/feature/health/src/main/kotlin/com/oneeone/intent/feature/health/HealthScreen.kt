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
                if (state == AppRunState.UNCONFIGURED) {
                    Spacer(Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.95f))
                            .clickable(onClick = onOpenPermission)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Text("去开权限", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF565F79))
                    }
                } else if (!healthState.listenerConnected && onReconnect != null) {
                    TextButton(onClick = onReconnect) {
                        Text("尝试重连监听", color = Color.White)
                    }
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

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .background(CardBg, RoundedCornerShape(16.dp))
                .border(1.dp, DividerSoft, RoundedCornerShape(16.dp))
                .padding(horizontal = 16.dp, vertical = 6.dp),
        ) {
            capabilities.forEach { (label, ok) ->
                CapabilityRow(label = label, available = ok)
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
private fun CapabilityRow(label: String, available: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 13.sp, color = TextPrimary)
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


