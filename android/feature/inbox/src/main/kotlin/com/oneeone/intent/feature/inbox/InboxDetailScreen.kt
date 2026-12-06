package com.oneeone.intent.feature.inbox

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneeone.intent.data.NotificationRecord
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val BrandIndigo = Color(0xFF3B4BA8)
private val BrandTeal = Color(0xFF0F9D82)
private val TextPrimary = Color(0xFF1B1D2B)
private val TextSecondary = Color(0xFF6B7086)
private val DividerSoft = Color(0xFFE7E9F2)
private val SurfaceSoft = Color(0xFFF4F5FA)

@Composable
fun InboxDetailScreen(
    record: NotificationRecord?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var corrected by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) {
                Text("← 返回", fontSize = 14.sp, color = BrandIndigo)
            }
        }

        if (record == null) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("记录不存在", fontSize = 15.sp, color = TextPrimary)
            }
            return@Column
        }

        val envelope = record.envelope
        val decision = record.decision
        val color = actionColor(decision.action)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Text("通知详情", fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
            Spacer(Modifier.height(4.dp))
            Text("裁决过程可回溯，原因码与规则都能对上", fontSize = 13.sp, color = TextSecondary)
            Spacer(Modifier.height(16.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White, RoundedCornerShape(16.dp))
                    .border(1.dp, DividerSoft, RoundedCornerShape(16.dp))
                    .padding(16.dp),
            ) {
                Text("原始通知", fontSize = 12.sp, color = TextSecondary)
                Spacer(Modifier.height(8.dp))
                Text(
                    envelope.title.ifBlank { "无标题通知" },
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    envelope.content.ifBlank { "无正文" },
                    fontSize = 13.sp,
                    color = TextSecondary,
                )
                Spacer(Modifier.height(12.dp))
                InfoLine("应用", envelope.packageName)
                InfoLine("分类", envelope.categoryHint.name)
                InfoLine("时间", fullTime(envelope.postedAtEpochMillis))
                if (envelope.sensitiveSignals.isNotEmpty()) {
                    InfoLine("敏感信号", envelope.sensitiveSignals.joinToString { it.name })
                }
            }

            Spacer(Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(color.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                    .border(1.dp, color.copy(alpha = 0.30f), RoundedCornerShape(16.dp))
                    .padding(16.dp),
            ) {
                Text("裁决结果", fontSize = 12.sp, color = TextSecondary)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        actionLabel(decision.action),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = color,
                    )
                    Spacer(Modifier.padding(horizontal = 6.dp))
                    Pill(text = decision.reasonCode, color = color)
                }
                Spacer(Modifier.height(12.dp))
                InfoLine("风险等级", decision.risk.name)
                InfoLine("置信度", decision.confidence.name)
                InfoLine("判定来源", decision.source.name)
                InfoLine("匹配规则", decision.matchedRuleId ?: "无（默认安全策略）")
                InfoLine("本地耗时", "${decision.latencyMillis} ms")
            }

            Spacer(Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceSoft, RoundedCornerShape(16.dp))
                    .padding(16.dp),
            ) {
                Text("这次裁决是怎么来的", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = TextPrimary)
                Spacer(Modifier.height(6.dp))
                Text(
                    "通知先转成 NotificationEnvelope，再按优先级匹配本地规则；" +
                        "命中安全策略（验证码、金额、低置信度）时强制保护，云端只给分类建议，不直接执行动作。",
                    fontSize = 12.sp,
                    color = TextSecondary,
                )
            }

            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { corrected = true },
                modifier = Modifier.fillMaxWidth().height(46.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (corrected) BrandTeal else Color.White,
                    contentColor = if (corrected) Color.White else BrandIndigo,
                ),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(
                    if (corrected) "已记录纠错样本" else "判断不对，帮我纠正",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, fontSize = 12.sp, color = TextSecondary)
        Text(value, fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.Medium)
    }
}

private fun fullTime(epochMillis: Long): String =
    SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()).format(Date(epochMillis))
