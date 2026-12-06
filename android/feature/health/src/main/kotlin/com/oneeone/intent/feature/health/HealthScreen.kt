package com.oneeone.intent.feature.health

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneeone.intent.model.AppRunState
import com.oneeone.intent.model.HealthState
import com.oneeone.intent.model.VerificationLevel

private val BrandIndigo = Color(0xFF3B4BA8)
private val BrandTeal = Color(0xFF0F9D82)
private val AlertOrange = Color(0xFFE0602A)
private val ProtectGreen = Color(0xFF118A72)
private val TextPrimary = Color(0xFF1B1D2B)
private val TextSecondary = Color(0xFF6B7086)
private val DividerSoft = Color(0xFFE7E9F2)
private val SurfaceSoft = Color(0xFFF4F5FA)

@Composable
fun HealthScreen(
    healthState: HealthState,
    onToggleProtection: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val running = healthState.appState == AppRunState.RUNNING || healthState.appState == AppRunState.DEGRADED
    val capabilities = listOf(
        "通知访问" to healthState.notificationAccessGranted,
        "免打扰策略" to healthState.policyAccessGranted,
        "通知发送" to healthState.notificationPostingGranted,
        "监听连接" to healthState.listenerConnected,
        "系统预静音" to healthState.preSilenceAvailable,
        "代理提醒" to healthState.proxyAlertAvailable,
    )
    val available = capabilities.count { it.second }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp)) {
            Text("运行状态", fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
            Spacer(Modifier.height(4.dp))
            Text("系统能力逐项体检，缺失项会明确降级", fontSize = 13.sp, color = TextSecondary)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .background(
                    Brush.linearGradient(
                        if (running) listOf(Color(0xFF11A98C), Color(0xFF0C7F6A))
                        else listOf(Color(0xFF7E86A0), Color(0xFF5A6076)),
                    ),
                    RoundedCornerShape(20.dp),
                )
                .padding(18.dp),
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (running) "运行正常" else "已暂停",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Spacer(Modifier.padding(horizontal = 6.dp))
                    Box(
                        modifier = Modifier
                            .background(Color.White.copy(alpha = 0.18f), RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                    ) {
                        Text(healthState.appState.name, fontSize = 10.sp, color = Color.White)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "可用能力 $available / ${capabilities.size}",
                    fontSize = 13.sp,
                    color = Color.White.copy(alpha = 0.9f),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    verificationText(healthState.verificationLevel),
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.75f),
                )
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
                .background(Color.White, RoundedCornerShape(16.dp))
                .border(1.dp, DividerSoft, RoundedCornerShape(16.dp))
                .padding(horizontal = 16.dp, vertical = 6.dp),
        ) {
            capabilities.forEach { (label, ok) ->
                CapabilityRow(label = label, available = ok)
            }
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
                modifier = Modifier.fillMaxWidth().height(46.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (running) Color.White else BrandTeal,
                    contentColor = if (running) BrandIndigo else Color.White,
                ),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(if (running) "暂停保护" else "开启保护", fontSize = 14.sp)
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

private fun verificationText(level: VerificationLevel): String = when (level) {
    VerificationLevel.FAKE_ONLY -> "验证等级：仅 Fake 模拟，未上真机"
    VerificationLevel.EMULATOR_VERIFIED -> "验证等级：已在模拟器验证"
    VerificationLevel.DEVICE_REQUIRED -> "验证等级：需要真机验证"
    VerificationLevel.DEVICE_VERIFIED -> "验证等级：已在真机验证"
}
