package com.oneeone.intent.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 隐私设置（PRD 8 FR-15）：云端分类开关、保留周期、导出、清除。
 *
 * 这里只放真实能生效的开关：云端默认关闭、保留周期真的过滤收纳箱、导出真的写一份 JSON、
 * 清除真的按弹窗列的三项删。脱敏规则写在说明里，不在界面上造假动作。
 */
@Composable
fun PrivacySettingsScreen(
    cloudAiEnabled: Boolean,
    onCloudAiChange: (Boolean) -> Unit,
    retentionDays: Int,
    onRetentionChange: (Int) -> Unit,
    onExport: () -> String?,
    onClearLocalData: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirming by remember { mutableStateOf(false) }
    var exportNote by remember { mutableStateOf<String?>(null) }

    Column(modifier.fillMaxWidth()) {
        SubPageHeader("隐私设置", onBack)
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        ) {
            item {
                Panel {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "云端 AI 分类",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = TextPrimary,
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                if (cloudAiEnabled) "疑难通知会脱敏后发给云端判一次" else "只在本地判断，正文不出设备",
                                fontSize = 12.sp,
                                color = TextSecondary,
                            )
                        }
                        Switch(checked = cloudAiEnabled, onCheckedChange = onCloudAiChange)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "验证码、手机号、证件号、银行卡号、订单号、金额和地址在上传前先脱敏；服务端不保存通知原文。关闭后疑难通知一律按保护处理。",
                        fontSize = 12.sp,
                        color = TextSecondary,
                        lineHeight = 18.sp,
                    )
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
            item {
                Panel {
                    Text("通知保留", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = TextPrimary)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "超过周期的通知不再出现在收纳箱，规则和纠错记录不受影响。",
                        fontSize = 12.sp,
                        color = TextSecondary,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RetentionChip("1 天", retentionDays == 1) { onRetentionChange(1) }
                        RetentionChip("5 天", retentionDays == 5) { onRetentionChange(5) }
                        RetentionChip("30 天", retentionDays == 30) { onRetentionChange(30) }
                        RetentionChip("永久", retentionDays == 0) { onRetentionChange(0) }
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
            item {
                Panel {
                    Text("数据", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = TextPrimary)
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                exportNote = onExport()
                            }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("导出本机数据", fontSize = 15.sp, color = TextPrimary, modifier = Modifier.weight(1f))
                        Text("JSON", fontSize = 12.sp, color = TextSecondary)
                    }
                    if (exportNote != null) {
                        Text(
                            "已生成 ${exportNote}，在分享面板里选一个应用就能发出去。",
                            fontSize = 12.sp,
                            color = TextSecondary,
                            lineHeight = 18.sp,
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                    MenuDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { confirming = true }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("清除本机数据", fontSize = 15.sp, color = AlertOrange, modifier = Modifier.weight(1f))
                        Text("不可恢复", fontSize = 12.sp, color = TextSecondary)
                    }
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }

    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            containerColor = CardBg,
            title = { Text("清除本机数据", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary) },
            text = {
                Column {
                    Text("会删除：", fontSize = 13.sp, color = TextPrimary, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(6.dp))
                    Text("· 收纳箱里的通知历史与处理结果", fontSize = 13.sp, color = TextSecondary)
                    Text("· 纠错记录", fontSize = 13.sp, color = TextSecondary)
                    Spacer(Modifier.height(10.dp))
                    Text("会保留：", fontSize = 13.sp, color = TextPrimary, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(6.dp))
                    Text("· 已建好的规则", fontSize = 13.sp, color = TextSecondary)
                    Text("· 账号与外观设置", fontSize = 13.sp, color = TextSecondary)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onClearLocalData()
                    confirming = false
                }) { Text("清除", color = AlertOrange) }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text("取消", color = TextSecondary) }
            },
        )
    }
}

@Composable
private fun RetentionChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .height(34.dp)
            .background(
                if (selected) BrandIndigo else SurfaceSoft,
                RoundedCornerShape(50),
            )
            .border(
                1.dp,
                if (selected) BrandIndigo else DividerSoft,
                RoundedCornerShape(50),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) Color.White else TextPrimary,
        )
    }
}

