package com.oneeone.intent

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.oneeone.intent.ui.IntentTheme
import kotlinx.coroutines.launch

/** Present only in the explicitly selected httpDebug APK. */
class HttpConnectionActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val runtime = (application as IntentApplication).cloudRuntime
        setContent {
            IntentTheme {
                val status by runtime.state.collectAsState()
                var username by remember { mutableStateOf("") }
                var password by remember { mutableStateOf("") }
                var register by remember { mutableStateOf(false) }
                var busy by remember { mutableStateOf(false) }
                val scope = rememberCoroutineScope()
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
                    Text("连接测试服务")
                    Spacer(Modifier.height(12.dp))
                    Text("使用本机测试服务的账号。连接仅在本次进程中保留，重启后需要重新连接。")
                    Text("服务地址  ${runtime.baseUrl}")
                    OutlinedTextField(username, { username = it }, label = { Text("测试账号") },
                        singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(password, { password = it }, label = { Text("测试密码") },
                        visualTransformation = PasswordVisualTransformation(), singleLine = true,
                        enabled = !busy, modifier = Modifier.fillMaxWidth())
                    Checkbox(register, { register = it }, enabled = !busy)
                    Text("创建临时测试账号")
                    Text(status.message)
                    Button(
                        enabled = !busy && username.isNotBlank() && password.length >= 6,
                        onClick = {
                            scope.launch {
                                busy = true
                                try {
                                    runtime.connect(username.trim(), password, register)
                                    password = ""
                                } finally { busy = false }
                            }
                        },
                    ) { Text(if (busy) "正在连接" else "连接") }
                    TextButton(onClick = runtime::disconnect, enabled = !busy) { Text("断开连接") }
                    TextButton(onClick = { finish() }) { Text("返回应用") }
                    Text("连接后可生成规则草稿。通知分类需在隐私设置中主动开启。")
                }
            }
        }
    }
}
