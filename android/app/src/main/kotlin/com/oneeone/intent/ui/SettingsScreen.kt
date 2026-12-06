package com.oneeone.intent.ui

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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SettingsScreen(
    nickname: String?,
    cacheSizeMb: Float,
    onClearCache: () -> Unit,
    onLogout: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenHealth: () -> Unit,
    onOpenCorrection: () -> Unit,
    onOpenDeveloper: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        SubPageHeader("设置", onBack)
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        ) {
            item {
                Panel {
                    Text("账号管理", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Spacer(Modifier.height(8.dp))
                    InfoRow("当前账号", nickname ?: "未登录")
                    if (nickname != null) {
                        MenuDivider()
                        MenuRow(title = "退出登录", icon = Icons.AutoMirrored.Filled.ExitToApp, onClick = onLogout)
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
                    Text("关于", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Spacer(Modifier.height(4.dp))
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
            item { Spacer(Modifier.height(12.dp)) }
            item {
                Panel {
                    Text("开发者", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Spacer(Modifier.height(4.dp))
                    MenuRow(
                        title = "开发者模式",
                        icon = Icons.Filled.Build,
                        onClick = onOpenDeveloper,
                    )
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

