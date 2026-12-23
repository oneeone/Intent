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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneeone.intent.ChatMessage

private val quickSays = listOf(
    "快递的通知留着，晚上一起提醒我",
    "银行和验证码一律立刻响",
    "外卖促销全部收起来，别打扰我",
)

/**
 * A2 页面：跟用户对话，聊出来的规则都收进「我的 › 用户自定义」。
 * 第一周没接大模型，回复用本地模板，交互和接上以后一致。
 */
@Composable
fun AssistantScreen(
    messages: List<ChatMessage>,
    onSend: (String) -> Unit,
    onCreateRule: (String) -> Unit,
    onOpenCorrection: () -> Unit,
    onCorrection: (String) -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onAnchor: (String, androidx.compose.ui.geometry.Rect) -> Unit = { _, _ -> },
    showBack: Boolean = true,
) {
    var input by remember { mutableStateOf("") }
    var showCorrection by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    Column(modifier.fillMaxWidth().imePadding()) {
        if (showBack) {
            SubPageHeader("意图助手", onBack)
        } else {
            // 底部一级页，不给返回箭头，免得点了没反应
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Intent",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "纠错",
                    fontSize = 12.sp,
                    color = BrandIndigo,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .onGloballyPositioned { onAnchor("ai.correct", it.boundsInRoot()) }
                        .background(BrandIndigo.copy(alpha = 0.10f), RoundedCornerShape(50))
                        .clickable { showCorrection = true }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(messages, key = { it.id }) { message ->
                if (message.fromUser) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Text(
                            message.text,
                            fontSize = 14.sp,
                            color = Color.White,
                            lineHeight = 21.sp,
                            modifier = Modifier
                                .background(BrandIndigo, RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp))
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    }
                } else {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                        Column(
                            modifier = Modifier
                                .background(CardBg, RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp))
                                .border(1.dp, StrokeSoft, RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp))
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                        ) {
                            Text(message.text, fontSize = 14.sp, color = TextPrimary, lineHeight = 21.sp)
                            val ruleText = message.ruleText
                            if (ruleText != null) {
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    "就这么设置",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White,
                                    modifier = Modifier
                                        .background(BrandIndigo, RoundedCornerShape(10.dp))
                                        .clickable { onCreateRule(ruleText) }
                                        .padding(horizontal = 14.dp, vertical = 9.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (messages.size == 1) {
                item {
                    Column(modifier = Modifier.padding(top = 6.dp)) {
                        Text(
                            "说一句话，就能定一条规则",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "生成的规则会自动启用，之后想改条件、改处理方式，到「规则」页那条改就行。",
                            fontSize = 11.sp,
                            color = TextSecondary,
                            lineHeight = 17.sp,
                        )
                        Spacer(Modifier.height(12.dp))
                        Text("不知道怎么说，点一句改改", fontSize = 11.sp, color = TextSecondary)
                        Spacer(Modifier.height(8.dp))
                        quickSays.forEach { sample ->
                            Text(
                                sample,
                                fontSize = 13.sp,
                                color = TextPrimary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .background(CardBg, RoundedCornerShape(12.dp))
                                    .border(1.dp, StrokeSoft, RoundedCornerShape(12.dp))
                                    .clickable { input = sample }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .onGloballyPositioned { onAnchor("ai.input", it.boundsInRoot()) }
                .fillMaxWidth()
                .background(CardBg)
                .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it.take(120) },
                placeholder = { Text("说一句就能定规则，比如外卖通知全部静默", fontSize = 13.sp, color = TextSecondary) },
                textStyle = TextStyle(fontSize = 14.sp, color = TextPrimary, lineHeight = 20.sp),
                shape = RoundedCornerShape(16.dp),
                maxLines = 3,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = SurfaceSoft,
                    unfocusedContainerColor = SurfaceSoft,
                    focusedBorderColor = BrandIndigo,
                    unfocusedBorderColor = StrokeSoft,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    cursorColor = BrandIndigo,
                ),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            val canSend = input.isNotBlank()
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(if (canSend) BrandIndigo else BrandIndigo.copy(alpha = 0.3f), CircleShape)
                    .clickable(enabled = canSend) {
                        onSend(input)
                        input = ""
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Send,
                    contentDescription = "发送",
                    tint = Color.White,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
    }
    if (showCorrection) {
        var correctionText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCorrection = false },
            containerColor = CardBg,
            title = { Text("错误反馈", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary) },
            text = {
                Column {
                    OutlinedTextField(
                        value = correctionText,
                        onValueChange = { correctionText = it.take(80) },
                        placeholder = { Text("比如：外卖的通知不用收起来", fontSize = 13.sp, color = TextSecondary) },
                        textStyle = TextStyle(fontSize = 14.sp, color = TextPrimary),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SurfaceSoft,
                            unfocusedContainerColor = SurfaceSoft,
                            focusedBorderColor = BrandIndigo,
                            unfocusedBorderColor = StrokeSoft,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            cursorColor = BrandIndigo,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onCorrection(correctionText)
                        showCorrection = false
                    },
                    enabled = correctionText.isNotBlank(),
                ) { Text("提交") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showCorrection = false
                    onOpenCorrection()
                }) { Text("看纠错记录") }
            },
        )
    }
}
