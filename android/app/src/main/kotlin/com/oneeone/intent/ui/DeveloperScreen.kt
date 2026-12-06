package com.oneeone.intent.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeveloperScreen(
    rememberTime: String,
    preferenceTone: String,
    onSetRememberTime: (String) -> Unit,
    onSetPreferenceTone: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showTimePicker by remember { mutableStateOf(false) }
    val hour = rememberTime.substringBefore(":").toIntOrNull() ?: 8
    val minute = rememberTime.substringAfter(":", "00").toIntOrNull() ?: 0
    val pickerState = rememberTimePickerState(initialHour = hour, initialMinute = minute, is24Hour = true)

    Column(modifier.fillMaxWidth()) {
        SubPageHeader("开发者模式", onBack)
        LazyColumn(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)) {
            item {
                Panel {
                    Text("提醒偏好", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showTimePicker = true }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("每天几点提醒", fontSize = 15.sp, color = TextPrimary)
                            Spacer(Modifier.height(3.dp))
                            Text("到点把重要的事整理成一条推给你", fontSize = 12.sp, color = TextSecondary)
                        }
                        Text(
                            text = rememberTime,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = BrandIndigo,
                        )
                    }
                    MenuDivider()
                    Text(
                        "消息更倾向",
                        fontSize = 15.sp,
                        color = TextPrimary,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    Spacer(Modifier.height(3.dp))
                    Text("拿不准的时候，希望它怎么处理", fontSize = 12.sp, color = TextSecondary)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ToneChip("只看重要的", "important", preferenceTone, onSetPreferenceTone, Modifier.weight(1f))
                        ToneChip("均衡", "balanced", preferenceTone, onSetPreferenceTone, Modifier.weight(1f))
                        ToneChip("尽量都提醒", "all", preferenceTone, onSetPreferenceTone, Modifier.weight(1f))
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
            item {
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("接入 AI", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                        Spacer(Modifier.weight(1f))
                        Box(
                            modifier = Modifier
                                .background(BrandIndigo.copy(alpha = 0.10f), RoundedCornerShape(50))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text("开发中", fontSize = 10.sp, color = BrandIndigo, fontWeight = FontWeight.Medium)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "接上你自己的模型，用一句话描述的规则就由它来生成",
                        fontSize = 12.sp,
                        color = TextSecondary,
                    )
                    Spacer(Modifier.height(10.dp))
                    AiField("服务地址", "还没有填")
                    Spacer(Modifier.height(8.dp))
                    AiField("模型名称", "还没有填")
                    Spacer(Modifier.height(8.dp))
                    AiField("API 密钥", "还没有填")
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }

    if (showTimePicker) {
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("每天几点提醒", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
            text = { TimePicker(state = pickerState) },
            confirmButton = {
                TextButton(onClick = {
                    val text = "%02d:%02d".format(pickerState.hour, pickerState.minute)
                    onSetRememberTime(text)
                    showTimePicker = false
                }) {
                    Text("确定", color = BrandIndigo)
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("取消", color = TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun ToneChip(
    label: String,
    value: String,
    current: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val selected = current == value
    Box(
        modifier = modifier
            .height(40.dp)
            .background(if (selected) BrandIndigo else Color.White, RoundedCornerShape(12.dp))
            .border(1.dp, if (selected) BrandIndigo else DividerSoft, RoundedCornerShape(12.dp))
            .clickable { onSelect(value) },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = if (selected) Color.White else TextPrimary,
        )
    }
}

@Composable
private fun AiField(label: String, hint: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceSoft, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 13.sp, color = TextPrimary, modifier = Modifier.weight(1f))
        Text(hint, fontSize = 12.sp, color = TextSecondary)
    }
}
