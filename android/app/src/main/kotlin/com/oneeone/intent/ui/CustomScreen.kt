package com.oneeone.intent.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneeone.intent.CustomEntry
import com.oneeone.intent.feature.common.IntentEmptyState

/**
 * 「我的 › 用户自定义」：只放跟 Intent 聊完天、真的生效了的设置。
 * 这里只看不改，要改回 Intent 里再聊一句。
 */
@Composable
fun CustomScreen(
    entries: List<CustomEntry>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        SubPageHeader("用户自定义", onBack)
        if (entries.isEmpty()) {
            IntentEmptyState(
                title = "还没有设置",
                detail = "到 Intent 页说一句，比如「外卖促销都收起来」",
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Text(
                        text = "共 ${entries.size} 条",
                        fontSize = 12.sp,
                        color = TextSecondary,
                        modifier = Modifier.padding(start = 4.dp, bottom = 2.dp),
                    )
                }
                items(entries, key = { it.id }) { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(CardBg)
                            .border(1.dp, StrokeSoft, RoundedCornerShape(18.dp))
                            .padding(horizontal = 15.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // 左侧主色竖条，一眼看出这条是生效状态
                        Box(
                            modifier = Modifier
                                .size(width = 3.dp, height = 46.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(BrandIndigo),
                        )
                        Spacer(Modifier.size(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        entry.title,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextPrimary,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(entry.at, fontSize = 11.sp, color = TextSecondary)
                                }
                                Spacer(Modifier.height(5.dp))
                                Text(entry.detail, fontSize = 12.5.sp, color = TextSecondary, lineHeight = 19.sp)
                                Spacer(Modifier.height(10.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(15.dp)
                                            .background(BrandIndigo.copy(alpha = 0.14f), CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = BrandIndigo,
                                            modifier = Modifier.size(9.dp),
                                        )
                                    }
                                    Spacer(Modifier.size(5.dp))
                                    Text("已生效", fontSize = 11.sp, color = BrandIndigo)
                                }
                            }
                    }
                }
                item { Spacer(Modifier.height(20.dp)) }
            }
        }
    }
}
