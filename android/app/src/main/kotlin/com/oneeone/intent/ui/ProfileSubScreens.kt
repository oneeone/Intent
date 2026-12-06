package com.oneeone.intent.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import com.oneeone.intent.data.NotificationRecord

@Composable
internal fun SubPageHeader(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 20.dp, top = 12.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "返回",
                tint = TextPrimary,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.size(10.dp))
        Text(
            text = title,
            fontSize = 19.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
        )
    }
}

@Composable
fun HelpScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val items = listOf(
        "开启保护" to "在首页点「开启保护」，按系统提示允许通知访问即可。",
        "新建规则" to "规则页右上角点「+」，一句话描述你想怎么处理；生成草稿后可以自己挑分类，优先级填 0-100，数字越大越优先。",
        "修改规则" to "在规则列表点任意一条，名字、关键词、分类、优先级和处理方式都能改。",
        "收纳箱" to "被保护、提醒和收纳的通知都在这里，按优先级从高到低排。",
        "左滑完成" to "在收纳箱里向左滑一条通知，就把它标成已完成并收走；首页和我的页的「今日已处理」说的就是今天左滑掉的条数。",
        "账号" to "登录后，记录、规则、头像和名字都只属于这个手机号，别的账号看不到；退出登录回到本地默认那一份，再登录还能拿回来。",
        "纠错" to "打开一条通知详情，点「判断不对」告诉我们正确的处理方式。",
        "开发者模式" to "设置里的「开发者模式」可以模拟各类通知进来、改偏好、清空收纳箱。",
    )
    Column(modifier.fillMaxWidth()) {
        SubPageHeader("使用帮助", onBack)
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items.size) { index ->
                val (title, body) = items[index]
                Panel {
                    Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = TextPrimary)
                    Spacer(Modifier.height(6.dp))
                    Text(body, fontSize = 13.sp, color = TextSecondary)
                }
            }
        }
    }
}

@Composable
fun FeedbackScreen(
    sent: Boolean,
    onSend: (String) -> Unit,
    onReset: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var text by remember { mutableStateOf("") }
    Column(modifier.fillMaxWidth()) {
        SubPageHeader("建议与反馈", onBack)
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            if (sent) {
                Panel {
                    Text("已收到，谢谢你", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = ProtectGreen)
                    Spacer(Modifier.height(6.dp))
                    Text("你的反馈会帮助我们把判断做得更准。", fontSize = 13.sp, color = TextSecondary)
                    Spacer(Modifier.height(10.dp))
                    TextButton(onClick = {
                        text = ""
                        onReset()
                    }) {
                        Text("再写一条", color = BrandIndigo, fontSize = 13.sp)
                    }
                }
            } else {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth().height(190.dp),
                    label = { Text("说说哪里不好用") },
                    placeholder = { Text("比如：某类通知被误收纳了") },
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = SurfaceSoft,
                        unfocusedContainerColor = SurfaceSoft,
                        focusedBorderColor = BrandIndigo,
                        unfocusedBorderColor = StrokeSoft,
                        focusedLabelColor = BrandIndigo,
                        unfocusedLabelColor = TextSecondary,
                    ),
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { onSend(text) },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandIndigo),
                ) {
                    Text("提交", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun CorrectionScreen(
    records: List<NotificationRecord>,
    correctedIds: Set<String>,
    onMarkCorrected: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        SubPageHeader("纠错记录", onBack)
        if (records.isEmpty()) {
            EmptyBlock("暂无记录", "收到通知后可以在这里纠正判断")
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(records.size) { index ->
                    val record = records[index]
                    val done = correctedIds.contains(record.envelope.eventId)
                    Panel {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = record.envelope.title.ifBlank { "无标题通知" },
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = TextPrimary,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "当前判断：${actionLabel(record.decision.action)}",
                                    fontSize = 12.sp,
                                    color = TextSecondary,
                                )
                            }
                            if (done) {
                                Pill(text = "已反馈", color = ProtectGreen)
                            } else {
                                TextButton(onClick = { onMarkCorrected(record.envelope.eventId) }) {
                                    Text("判断不对", fontSize = 13.sp, color = AlertOrange)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PrivacyScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val sections = listOf(
        "通知内容" to "通知的判断在本机完成，通知正文不会上传到服务器。",
        "本地数据" to "规则、判断记录和偏好只保存在这台设备上。",
        "权限用途" to "通知访问权限仅用于读取通知并决定是否打扰你。",
        "你的选择" to "你可以随时在系统设置里关闭权限，或清除本机数据。",
    )
    Column(modifier.fillMaxWidth()) {
        SubPageHeader("隐私协议", onBack)
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(sections.size) { index ->
                val (title, body) = sections[index]
                Panel {
                    Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = TextPrimary)
                    Spacer(Modifier.height(6.dp))
                    Text(body, fontSize = 13.sp, color = TextSecondary)
                }
            }
        }
    }
}

