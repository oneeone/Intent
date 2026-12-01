package com.oneeone.intent.feature.health

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.oneeone.intent.model.HealthState

@Composable
fun HealthScreen(
    healthState: HealthState,
    onToggleProtection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("运行状态", style = MaterialTheme.typography.headlineMedium)
        Text("${healthState.appState} · ${healthState.verificationLevel}")
        HealthItem("通知访问", healthState.notificationAccessGranted)
        HealthItem("监听连接", healthState.listenerConnected)
        HealthItem("免打扰策略权限", healthState.policyAccessGranted)
        HealthItem("系统预静音", healthState.preSilenceAvailable)
        HealthItem("代理提醒", healthState.proxyAlertAvailable)
        healthState.limitations.forEach { limitation ->
            Text("限制：$limitation", color = MaterialTheme.colorScheme.error)
        }
        Button(onClick = onToggleProtection, modifier = Modifier.fillMaxWidth()) {
            Text(if (healthState.appState.name.contains("PAUSED")) "开启 Fake 保护" else "暂停保护")
        }
    }
}

@Composable
private fun HealthItem(label: String, available: Boolean) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label)
            Text(if (available) "可用" else "不可用", color = if (available) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
        }
    }
}
