package com.oneeone.intent.feature.rules

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.oneeone.intent.model.Rule

@Composable
fun RulesScreen(rules: List<Rule>, onAddSampleRule: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxSize().padding(16.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("规则", style = MaterialTheme.typography.headlineMedium)
            Button(onClick = onAddSampleRule) { Text("添加示例") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 12.dp)) {
            if (rules.isEmpty()) {
                item { Text("还没有规则。添加示例规则体验本地决策。") }
            }
            items(rules, key = Rule::id) { rule ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(rule.name, style = MaterialTheme.typography.titleMedium)
                        Text("动作：${rule.action} · 优先级：${rule.priority}")
                        Text("关键词：${rule.keywords.joinToString().ifBlank { "无" }}")
                    }
                }
            }
        }
    }
}
