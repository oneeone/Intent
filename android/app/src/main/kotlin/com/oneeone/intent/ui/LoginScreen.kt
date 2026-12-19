package com.oneeone.intent.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneeone.intent.CodeRequestState
import kotlinx.coroutines.delay

@Composable
fun LoginScreen(
    codeRequest: CodeRequestState,
    loginError: String?,
    onRequestCode: (String) -> Unit,
    onClearError: () -> Unit,
    onSubmit: (String, String) -> Unit,
    onBack: () -> Unit,
    onOpenPrivacy: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var phone by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var countdown by remember { mutableStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var agreed by remember { mutableStateOf(true) }

    // 真的发出去了才开始倒计时；发送失败不倒计时，用户马上能重试
    LaunchedEffect(codeRequest.sent) {
        if (codeRequest.sent) countdown = 60
    }

    LaunchedEffect(countdown) {
        if (countdown > 0) {
            delay(1000)
            countdown -= 1
        }
    }

    val phoneReady = phone.length == 11
    val canSubmit = phoneReady && code.length == 6

    Column(modifier = modifier.fillMaxSize()) {
        SubPageHeader("登录", onBack)
        Column(modifier = Modifier.padding(horizontal = 24.dp)) {
            Spacer(Modifier.height(18.dp))
            Text(
                text = "手机号登录",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp,
                color = TextPrimary,
            )
            Spacer(Modifier.height(20.dp))
            OutlinedTextField(
                value = phone,
                onValueChange = {
                    phone = it.filter(Char::isDigit).take(11)
                    error = null
                    onClearError()
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("手机号") },
                placeholder = { Text("请输入 11 位手机号") },
                prefix = { Text("+86  ", fontSize = 15.sp, color = TextSecondary) },
                leadingIcon = {
                    Icon(Icons.Filled.Phone, contentDescription = null, tint = BrandIndigo, modifier = Modifier.size(19.dp))
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = SurfaceSoft,
                    unfocusedContainerColor = SurfaceSoft,
                    focusedBorderColor = BrandIndigo,
                    unfocusedBorderColor = StrokeSoft,
                    focusedLabelColor = BrandIndigo,
                    unfocusedLabelColor = TextSecondary,
                ),
            )
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = code,
                    onValueChange = {
                        code = it.filter(Char::isDigit).take(6)
                        error = null
                        onClearError()
                    },
                    modifier = Modifier.weight(1f),
                    label = { Text("验证码") },
                    placeholder = { Text("6 位数字") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = SurfaceSoft,
                        unfocusedContainerColor = SurfaceSoft,
                        focusedBorderColor = BrandIndigo,
                        unfocusedBorderColor = StrokeSoft,
                        focusedLabelColor = BrandIndigo,
                        unfocusedLabelColor = TextSecondary,
                    ),
                )
                Spacer(Modifier.width(10.dp))
                Button(
                    onClick = {
                        error = null
                        onRequestCode(phone)
                    },
                    enabled = phoneReady && countdown == 0 && !codeRequest.sending,
                    modifier = Modifier.height(56.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandIndigo.copy(alpha = 0.12f),
                        contentColor = BrandIndigo,
                        disabledContainerColor = SurfaceSoft,
                        disabledContentColor = TextSecondary,
                    ),
                    elevation = null,
                ) {
                    Text(
                        text = when {
                            codeRequest.sending -> "发送中"
                            countdown > 0 -> "${countdown}s"
                            else -> "获取验证码"
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
            val message = codeRequest.error ?: loginError ?: error
            if (message != null) {
                Spacer(Modifier.height(10.dp))
                Text(message, fontSize = 12.sp, color = AlertOrange)
            } else if (codeRequest.sent) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "验证码已发出，5 分钟内有效。演示环境用 123456",
                    fontSize = 11.sp,
                    color = TextSecondary,
                )
            }
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = {
                    if (!phoneReady) {
                        error = "手机号需要 11 位"
                    } else if (code.length != 6) {
                        error = "验证码是 6 位数字"
                    } else if (!agreed) {
                        error = "请先勾选同意隐私协议"
                    } else {
                        error = null
                        onSubmit(phone, code)
                    }
                },
                enabled = canSubmit,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = BrandIndigo,
                    disabledContainerColor = BrandIndigo.copy(alpha = 0.35f),
                ),
            ) {
                Text("登录", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .background(if (agreed) BrandIndigo else Color.Transparent, CircleShape)
                        .border(1.dp, if (agreed) BrandIndigo else StrokeSoft, CircleShape)
                        .clickable { agreed = !agreed },
                    contentAlignment = Alignment.Center,
                ) {
                    if (agreed) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "未注册的手机号将自动创建账号，登录即表示同意",
                    fontSize = 11.sp,
                    color = TextSecondary,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = "隐私协议",
                    fontSize = 11.sp,
                    color = BrandIndigo,
                    modifier = Modifier
                        .padding(start = 2.dp)
                        .clickable(onClick = onOpenPrivacy),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}
