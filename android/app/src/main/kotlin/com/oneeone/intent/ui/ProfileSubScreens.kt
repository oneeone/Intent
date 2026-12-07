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
import com.oneeone.intent.feature.inbox.reasonTag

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
                .background(CardBg)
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

private data class HelpEntry(val title: String, val body: String)

private data class HelpSection(val title: String, val entries: List<HelpEntry>)

@Composable
fun HelpScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val sections = listOf(
        HelpSection(
            "通知保护",
            listOf(
                HelpEntry("开启与关闭保护", "在首页点击「开启保护」，并按系统提示允许通知访问权限，Intent 开始接收通知并按规则判断；点击「关闭保护」立即停止处理，期间不接收、不分析任何通知。"),
                HelpEntry("运行状态与权限", "「设置 - 运行状态」显示通知访问等权限是否就绪，并提供重新检测入口；状态异常时按页面提示逐项开启。"),
                HelpEntry("模拟模式", "运行状态页标注当前是否处于模拟模式，便于在没有真实通知时验证处理流程。"),
            ),
        ),
        HelpSection(
            "规则",
            listOf(
                HelpEntry("新建规则", "规则页点击右上角「＋」，用一句话描述处理习惯。生成草稿后可指定规则名称、分类、适用应用、优先级与处理方式，确认后保存生效。"),
                HelpEntry("优先级", "优先级取值范围为 0–100，数值越大越优先；多条规则同时命中时按优先级从高到低决定处理方式。"),
                HelpEntry("编辑规则", "点击任意一条规则卡片进入编辑页，可修改名称、关键词、分类、适用应用、优先级与处理方式。"),
                HelpEntry("启用与停用", "卡片右侧开关控制规则是否参与判断；长按卡片可快速切换启用状态，停用后规则保留，但不参与通知处理。"),
                HelpEntry("筛选规则", "规则页顶部按「全部 / 已启用 / 已停用」筛选列表，按钮上的数字为对应条数；页头的启用比例始终按全部规则计算。"),
                HelpEntry("删除规则", "点击卡片右下角「删除」移除该规则，删除后不再参与通知判断。"),
            ),
        ),
        HelpSection(
            "对话设置与纠错",
            listOf(
                HelpEntry("通过对话生成设置", "在 AI 页输入框描述需求，或直接点选示例句；Intent 给出处理方案与理解摘要，确认后生成规则，并记录到「用户自定义」。"),
                HelpEntry("纠错", "点击 AI 页右上角「纠错」，说明哪类通知的判断有误以及期望的处理方式；提交后进入纠错记录。"),
                HelpEntry("纠错记录", "「我的 - 纠错记录」分为两组：来自对话的 AI 纠错，以及在通知列表中标记为判断有误的记录，可逐条核对。"),
            ),
        ),
        HelpSection(
            "收纳箱",
            listOf(
                HelpEntry("查看通知", "收纳箱列出已保护、已提醒与已收纳的通知，按本机自然日分组，组内按优先级从高到低排列，卡片上标注来源应用、分类与命中方式。"),
                HelpEntry("筛选", "顶部提供全部、保护、提醒、收纳四项筛选，选择后仅显示对应类别；右上角「日期」可打开日历翻月选某一天，查看那天的通知，选「看全部」恢复。"),
                HelpEntry("按日期分组", "列表按本机自然日分段，段头显示当天共几条、已处理几条，跨天后自动归入新的分组。"),
                HelpEntry("标记完成", "向左滑动单条通知即标记为完成并移入已完成列表；首页状态卡中的「今日已处理」统计该项操作的数量。"),
                HelpEntry("手动添加", "点击右上角「＋」可手动填写标题、内容与处理方式，用于验证规则效果；手动记录会标注为手动来源。"),
                HelpEntry("处理依据", "进入通知详情可查看「为什么这样处理」，包括命中的规则、判断原因与依据说明。"),
            ),
        ),
        HelpSection(
            "我的",
            listOf(
                HelpEntry("账号与数据", "登录后，规则、记录、头像与昵称仅属于该手机号，其他账号不可见；退出登录后回到本地数据，重新登录可恢复。"),
                HelpEntry("头像与昵称", "点击头像可从相册选择图片或使用内置头像；点击昵称旁的编辑按钮可修改名称。"),
                HelpEntry("用户自定义", "在 Intent 中通过对话生成的设置会逐条记录在此，仅支持查看与核对，不提供修改入口。"),
                HelpEntry("主题与色卡", "主题可选白日或夜间；背景色卡显示最近使用的 5 个颜色，点击即应用，右侧圆钮打开取色盘，新选择的颜色进入色卡末尾。"),
                HelpEntry("设定规则与今日通知", "头部左侧为规则总条数，点击进入规则页；右侧为今天进入收纳箱的通知条数，按本机自然日零点切分，点击进入收纳箱。"),
            ),
        ),
        HelpSection(
            "其他",
            listOf(
                HelpEntry("设置", "「设置」中可查看账号信息、清理缓存、进入隐私说明与运行状态，或退出登录。"),
                HelpEntry("隐私说明", "说明 Intent 在本地处理通知与设置数据的方式，以及所申请权限的用途。"),
                HelpEntry("建议与反馈", "提交使用问题或改进建议；提交后可在同一页面继续填写。"),
                HelpEntry("新手引导", "「我的 - 更多 - 新手引导」可重新查看各功能页的引导说明。"),
            ),
        ),
    )
    Column(modifier.fillMaxWidth()) {
        SubPageHeader("使用帮助", onBack)
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            sections.forEach { section ->
                item {
                    Text(
                        section.title,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextSecondary,
                        modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 2.dp),
                    )
                }
                items(section.entries.size) { index ->
                    val entry = section.entries[index]
                    Panel {
                        Text(entry.title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = TextPrimary)
                        Spacer(Modifier.height(6.dp))
                        Text(entry.body, fontSize = 13.sp, color = TextSecondary, lineHeight = 20.sp)
                    }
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
    aiCorrections: List<String> = emptyList(),
) {
    Column(modifier.fillMaxWidth()) {
        SubPageHeader("纠错记录", onBack)
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 一、跟 Intent 聊天时说的「哪里不对」
            if (aiCorrections.isNotEmpty()) {
                item {
                    SectionTitle(
                        text = "AI 纠错",
                        modifier = Modifier.padding(start = 4.dp, top = 6.dp),
                    )
                }
                items(aiCorrections.size) { index ->
                    Panel {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    aiCorrections[index],
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = TextPrimary,
                                )
                            }
                            Pill(text = "已记录", color = BrandIndigo)
                        }
                    }
                }
            }

            // 二、日常通知里判断错的
            item {
                SectionTitle(
                    text = "日常纠错",
                    modifier = Modifier.padding(start = 4.dp, top = 10.dp),
                )
            }
            if (records.isEmpty()) {
                item { EmptyBlock("暂无记录", "收到通知后可以在这里纠正判断") }
            } else {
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
                                    text = "当前判断：${actionLabel(record.decision.action)}" +
                                        (reasonTag(record.decision.reasonCode)?.let { " · $it" } ?: ""),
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

