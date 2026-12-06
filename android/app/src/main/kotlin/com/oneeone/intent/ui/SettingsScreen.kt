package com.oneeone.intent.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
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

@Composable
fun SettingsScreen(
    totalRecords: Int,
    onClearRecords: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var lowDisturb by remember { mutableStateOf(true) }
    var nightQuiet by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        PageHeader(title = "设置", subtitle = "本机偏好，不随账号同步")
        Panel(modifier = Modifier.padding(horizontal = 20.dp)) {
            SwitchRow(
                title = "低打扰模式",
                desc = "只提醒被判定为重要的通知",
                checked = lowDisturb,
                onCheckedChange = { lowDisturb = it },
            )
            Spacer(Modifier.height(4.dp))
            SwitchRow(
                title = "夜间免打扰",
                desc = "22:00 至次日 07:00 只保留安全提醒",
                checked = nightQuiet,
                onCheckedChange = { nightQuiet = it },
            )
        }
        Spacer(Modifier.height(12.dp))
        Panel(modifier = Modifier.padding(horizontal = 20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("纠错样本", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = TextPrimary)
                    Text("已记录 $totalRecords 条裁决，可用于后续复核", fontSize = 12.sp, color = TextSecondary)
                }
            }
            Spacer(Modifier.height(10.dp))
            TextButton(onClick = onClearRecords) {
                Text("清除全部收纳记录", color = MaterialThemeColors.Danger, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        Panel(modifier = Modifier.padding(horizontal = 20.dp)) {
            Text("验证边界", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = TextPrimary)
            Spacer(Modifier.height(8.dp))
            Text(
                text = "当前为模拟器环境，通知监听、预静音、代理提醒均为 Fake 实现。" +
                    "涉及厂商 ROM 的结论必须在真机上重新验证后才能写进材料。",
                fontSize = 12.sp,
                color = TextSecondary,
            )
            Spacer(Modifier.height(12.dp))
            InfoRow("应用版本", "0.1.0")
            InfoRow("契约版本", "1.0.0")
            InfoRow("验证等级", "FAKE_ONLY")
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SwitchRow(
    title: String,
    desc: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = TextPrimary)
            Text(desc, fontSize = 12.sp, color = TextSecondary)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private object MaterialThemeColors {
    val Danger = Color(0xFFC0392B)
}
