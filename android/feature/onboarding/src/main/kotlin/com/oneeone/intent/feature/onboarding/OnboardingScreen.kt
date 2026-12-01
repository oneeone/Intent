package com.oneeone.intent.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun OnboardingScreen(onContinue: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text("Intent", style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.height(12.dp))
        Text("让重要通知被看见，让普通通知安静收纳。", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(24.dp))
        Text("系统会在本地完成最终判断。云端只提供规则和分类建议，低置信度或高风险通知默认保护。")
        Spacer(Modifier.height(12.dp))
        Text("当前版本运行在 Fake 模式：可以体验产品流程，但预静音和代理提醒仍需真机验证。")
        Spacer(Modifier.height(32.dp))
        Button(onClick = onContinue, modifier = Modifier.fillMaxWidth()) {
            Text("进入模拟体验")
        }
    }
}
