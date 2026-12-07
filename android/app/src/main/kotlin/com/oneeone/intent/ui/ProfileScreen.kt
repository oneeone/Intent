package com.oneeone.intent.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.Rule

@Composable
fun ProfileScreen(
    nickname: String?,
    phone: String?,
    avatar: Int,
    avatarImagePath: String?,
    ruleCount: Int,
    todayNotificationCount: Int,
    onOpenLogin: () -> Unit,
    onPickAvatarImage: (Uri) -> Unit,
    onChangeAvatar: (Int) -> Unit,
    onRename: (String) -> Unit,
    onOpenHelp: () -> Unit,
    onOpenFeedback: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenRules: () -> Unit,
    onOpenInbox: () -> Unit,
    onOpenCompleted: () -> Unit,
    customCount: Int = 0,
    onOpenCustom: () -> Unit = {},
    darkTheme: Boolean = UiPalette.dark,
    accentArgb: Int = UiPalette.accentArgb,
    onDarkTheme: (Boolean) -> Unit = {},
    onAccent: (Int) -> Unit = {},   // 传 ARGB
    accentHistory: List<Int> = DefaultAccentHistory,
    onAccentCustom: (Int) -> Unit = {},
    onAnchor: (String, androidx.compose.ui.geometry.Rect) -> Unit = { _, _ -> },
    onReplayTour: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var showAvatarPicker by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }

    val pickImage = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) onPickAvatarImage(uri)
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(bottom = 96.dp),
    ) {
        item {
            ProfileHeader(
                nickname = nickname,
                phone = phone,
                avatar = avatar,
                avatarImagePath = avatarImagePath,
                ruleCount = ruleCount,
                todayNotificationCount = todayNotificationCount,
                onAvatarClick = { showAvatarPicker = true },
                onNameClick = { showRename = true },
                onLoginClick = onOpenLogin,
                onOpenRules = onOpenRules,
                onOpenInbox = onOpenInbox,
                onOpenCompleted = onOpenCompleted,
            )
        }
        item {
            Panel(modifier = Modifier.padding(horizontal = 20.dp)) {
                Box(
                    modifier = Modifier.onGloballyPositioned { onAnchor("profile.custom", it.boundsInRoot()) },
                ) {
                    MenuRow(
                        title = "用户自定义",
                        icon = Icons.Filled.Star,
                        trailing = if (customCount == 0) "还没有" else "$customCount 条",
                        onClick = onOpenCustom,
                    )
                }
                MenuDivider()
                SettingRow(
                    title = "主题",
                    icon = Icons.Filled.Settings,
                ) {
                    ThemeChips(dark = darkTheme, onChange = onDarkTheme)
                }
                MenuDivider()
                Box(
                    modifier = Modifier.onGloballyPositioned { onAnchor("profile.colorcard", it.boundsInRoot()) },
                ) {
                    SettingRow(
                        title = "背景色卡",
                        icon = Icons.Filled.CheckCircle,
                    ) {
                        AccentDots(history = accentHistory, current = accentArgb, onPick = onAccent, onCustom = onAccentCustom)
                    }
                }
            }
        }
        item { SectionTitle(text = "更多") }
        item {
            Panel(modifier = Modifier.padding(horizontal = 20.dp)) {
                MenuRow(title = "新手引导", icon = Icons.Filled.CheckCircle, onClick = onReplayTour)
                MenuDivider()
                MenuRow(title = "使用帮助", icon = Icons.Filled.Info, onClick = onOpenHelp)
                MenuDivider()
                MenuRow(title = "建议与反馈", icon = Icons.AutoMirrored.Filled.Send, onClick = onOpenFeedback)
                MenuDivider()
                MenuRow(title = "设置", icon = Icons.Filled.Settings, onClick = onOpenSettings)
            }
        }
        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Intent v0.1.0", fontSize = 11.sp, color = TextSecondary)
            }
        }
    }

    if (showAvatarPicker) {
        AvatarPickerDialog(
            current = avatar,
            hasPhoto = avatarImagePath != null,
            onPickPhoto = {
                showAvatarPicker = false
                pickImage.launch("image/*")
            },
            onPickStyle = {
                onChangeAvatar(it)
                showAvatarPicker = false
            },
            onDismiss = { showAvatarPicker = false },
        )
    }

    if (showRename) {
        RenameDialog(
            current = nickname ?: "",
            onConfirm = {
                onRename(it)
                showRename = false
            },
            onDismiss = { showRename = false },
        )
    }
}

@Composable
private fun ProfileHeader(
    nickname: String?,
    phone: String?,
    avatar: Int,
    avatarImagePath: String?,
    ruleCount: Int,
    todayNotificationCount: Int,
    onAvatarClick: () -> Unit,
    onNameClick: () -> Unit,
    onLoginClick: () -> Unit,
    onOpenRules: () -> Unit,
    onOpenInbox: () -> Unit,
    onOpenCompleted: () -> Unit,
) {
    val loggedIn = phone != null
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(
                Brush.linearGradient(
                    accentGradient(),
                ),
            )
            .drawBehind {
                val radius = size.width * 0.55f
                val center = Offset(size.width * 0.95f, size.height * 0.02f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.22f), Color.Transparent),
                        center = center,
                        radius = radius,
                    ),
                    radius = radius,
                    center = center,
                )
            },
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(64.dp)) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .size(60.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, Color.White.copy(alpha = 0.55f), CircleShape)
                            .clickable(onClick = onAvatarClick),
                    ) {
                        UserAvatar(index = avatar, imagePath = avatarImagePath, size = 60.dp)
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(Color.White),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "更换头像",
                            tint = BrandIndigo,
                            modifier = Modifier.size(11.dp),
                        )
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onNameClick),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = nickname ?: "未登录",
                                fontSize = 27.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = "修改用户名字",
                                tint = Color.White.copy(alpha = 0.7f),
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                    if (loggedIn) {
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = maskPhone(phone!!),
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.84f),
                        )
                    }
                }
                if (!loggedIn) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White)
                            .clickable(onClick = onLoginClick)
                            .padding(horizontal = 16.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = "登录",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = BrandIndigo,
                        )
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Color.White.copy(alpha = 0.18f)),
            )
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeaderStat("$ruleCount", "设定规则", Modifier.weight(1f), onClick = onOpenRules)
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(26.dp)
                        .background(Color.White.copy(alpha = 0.20f)),
                )
                HeaderStat("$todayNotificationCount", "今日通知", Modifier.weight(1f), onClick = onOpenInbox)
            }
        }
    }
}

@Composable
private fun HeaderStat(value: String, label: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Column(
        modifier = modifier
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(Modifier.height(2.dp))
        Text(label, fontSize = 11.sp, color = Color.White.copy(alpha = 0.78f))
    }
}

@Composable
private fun AvatarPickerDialog(
    current: Int,
    hasPhoto: Boolean,
    onPickPhoto: () -> Unit,
    onPickStyle: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = { Text("换头像", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(SurfaceSoft)
                        .clickable(onClick = onPickPhoto)
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(BrandIndigo.copy(alpha = 0.12f), RoundedCornerShape(11.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, tint = BrandIndigo, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = if (hasPhoto) "重新从相册选取照片" else "从相册选取照片",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text("或者用预设头像", fontSize = 12.sp, color = TextSecondary)
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AvatarStyles.indices.chunked(3).forEach { chunk ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            chunk.forEach { index ->
                                Box(
                                    modifier = Modifier
                                        .then(
                                            if (index == current && !hasPhoto) {
                                                Modifier
                                                    .border(2.dp, BrandIndigo, CircleShape)
                                                    .padding(3.dp)
                                            } else {
                                                Modifier.padding(5.dp)
                                            },
                                        )
                                        .padding(horizontal = 12.dp)
                                        .clickable { onPickStyle(index) },
                                ) {
                                    AvatarBadge(index = index, size = 52.dp, showRing = false)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = TextSecondary)
            }
        },
    )
}

@Composable
private fun RenameDialog(
    current: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var value by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = { Text("用户名字", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it.take(12) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(value) }) {
                Text("保存", color = BrandIndigo)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = TextSecondary)
            }
        },
    )
}

@Composable
private fun ProfileSwitchRow(
    title: String,
    desc: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: ImageVector? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(BrandIndigo.copy(alpha = 0.10f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = BrandIndigo, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = TextPrimary)
            Spacer(Modifier.height(2.dp))
            Text(desc, fontSize = 12.sp, color = TextSecondary)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
internal fun MenuRow(
    title: String,
    onClick: () -> Unit,
    trailing: String? = null,
    icon: ImageVector? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(BrandIndigo.copy(alpha = 0.10f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = BrandIndigo, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(12.dp))
        }
        Text(title, fontSize = 15.sp, color = TextPrimary, modifier = Modifier.weight(1f))
        if (trailing != null) {
            Text(trailing, fontSize = 13.sp, color = TextSecondary)
            Spacer(Modifier.size(4.dp))
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
internal fun MenuDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 50.dp)
            .height(1.dp)
            .background(DividerSoft),
    )
}

/** 与 MenuRow 同款布局，但右侧可以放自绘控件（分段胶囊、色卡等）。 */
@Composable
private fun SettingRow(
    title: String,
    icon: ImageVector,
    trailing: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .background(BrandIndigo.copy(alpha = 0.10f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = BrandIndigo, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(title, fontSize = 15.sp, color = TextPrimary, modifier = Modifier.weight(1f))
        trailing()
    }
}

/** 白天 / 夜间二选一。 */
@Composable
private fun ThemeChips(dark: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(SurfaceSoft)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        listOf(false to "白日", true to "夜间").forEach { (value, label) ->
            val selected = dark == value
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) BrandIndigo else Color.Transparent)
                    .clickable { onChange(value) }
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
                Text(
                    text = label,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selected) Color.White else TextSecondary,
                )
            }
        }
    }
}

