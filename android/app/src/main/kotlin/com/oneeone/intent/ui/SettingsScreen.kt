package com.oneeone.intent.ui

import android.app.TimePickerDialog
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalTime

@Composable
fun SettingsScreen(
    nickname: String?,
    phone: String?,
    cacheSizeMb: Float,
    onClearCache: () -> Unit,
    onLogout: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenPrivacySettings: () -> Unit,
    onOpenHealth: () -> Unit,
    onOpenCorrection: () -> Unit,
    onRestoreDemoData: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    digestEnabled: Boolean = true,
    digestTime: String = "08:00",
    onDigestEnabledChange: (Boolean) -> Unit = {},
    onDigestTimeChange: (String) -> Unit = {},
    onOpenCloudConnection: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    var showDemoConfirm by remember { mutableStateOf(false) }

    Column(modifier.fillMaxWidth()) {
        SubPageHeader("设置", onBack)
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        ) {
            if (onOpenCloudConnection != null) {
                item {
                    Panel {
                        MenuRow(title = "连接测试服务", icon = Icons.Filled.Build, onClick = onOpenCloudConnection)
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
            item {
                Panel {
                    Text("账号管理", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Spacer(Modifier.height(8.dp))
                    InfoRow("当前账号", nickname ?: "未登录")
                    // 「有没有登录」按手机号判断：游客改过名字也不算登录，别冒出点了没反应的退出登录
                    if (phone != null) {
                        MenuDivider()
                        MenuRow(title = "退出登录", icon = Icons.AutoMirrored.Filled.ExitToApp, onClick = onLogout)
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
            item {
                Panel {
                    ProfileSwitchRow(
                        title = "每日收纳摘要",
                        desc = "保护开启时，每天汇总一次收纳条数和应用数。系统省电时提醒可能延后。",
                        checked = digestEnabled,
                        onCheckedChange = onDigestEnabledChange,
                    )
                    if (digestEnabled) {
                        MenuDivider()
                        MenuRow(title = "摘要提醒时间", trailing = digestTime, onClick = {
                            val time = runCatching { LocalTime.parse(digestTime) }.getOrDefault(LocalTime.of(8, 0))
                            TimePickerDialog(
                                context,
                                { _, hour, minute -> onDigestTimeChange(LocalTime.of(hour, minute).toString()) },
                                time.hour, time.minute, true,
                            ).show()
                        })
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
            item {
                Panel {
                    Text("存储", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Spacer(Modifier.height(4.dp))
                    MenuRow(
                        title = "清除缓存",
                        icon = Icons.Filled.Delete,
                        trailing = if (cacheSizeMb <= 0f) "已清理" else "%.1f MB".format(cacheSizeMb),
                        onClick = onClearCache,
                    )
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
            item {
                Panel {
                    Text("演示", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Spacer(Modifier.height(4.dp))
                    MenuRow(
                        title = "恢复演示数据",
                        icon = Icons.Filled.Refresh,
                        onClick = { showDemoConfirm = true },
                    )
                    Text(
                        "把这台手机上当前账号的规则、通知和纠错恢复成刚安装时的示例，演示前用。",
                        fontSize = 12.sp,
                        color = TextSecondary,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
            item {
                Panel {
                    Text("关于", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Spacer(Modifier.height(4.dp))
                    MenuRow(title = "隐私设置", icon = Icons.Filled.Lock, onClick = onOpenPrivacySettings)
                    MenuDivider()
                    MenuRow(title = "隐私协议", icon = Icons.Filled.Lock, onClick = onOpenPrivacy)
                    MenuDivider()
                    MenuRow(title = "运行状态", icon = Icons.Filled.Info, onClick = onOpenHealth)
                    MenuDivider()
                    MenuRow(title = "纠错记录", icon = Icons.Filled.CheckCircle, onClick = onOpenCorrection)
                    MenuDivider()
                    InfoRow("版本信息", "0.1.0")
                    InfoRow("更新时间", "2026.12")
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }

    if (showDemoConfirm) {
        AlertDialog(
            onDismissRequest = { showDemoConfirm = false },
            title = { Text("恢复演示数据？") },
            text = { Text("当前账号的规则、通知、完成状态和纠错记录都会换成刚安装时的示例数据。这个操作不能撤回。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDemoConfirm = false
                        onRestoreDemoData()
                    },
                ) {
                    Text("恢复")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDemoConfirm = false }) {
                    Text("取消")
                }
            },
        )
    }
}

