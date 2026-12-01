package com.oneeone.intent.feature.inbox

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.oneeone.intent.data.NotificationRecord

@Composable
fun InboxScreen(records: List<NotificationRecord>, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxSize().padding(16.dp)) {
        Text("收纳箱", style = MaterialTheme.typography.headlineMedium)
        Text("合成通知，不包含真实个人数据", modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(records, key = { it.envelope.notificationKey }) { record ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(record.envelope.title.ifBlank { "无标题通知" }, style = MaterialTheme.typography.titleMedium)
                        Text(record.envelope.content)
                        Text("${record.decision.action} · ${record.decision.reasonCode}", color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}
