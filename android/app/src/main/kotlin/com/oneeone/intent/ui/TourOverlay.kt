package com.oneeone.intent.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

data class TourStep(val route: String, val anchor: String, val title: String, val body: String)

/**
 * 直接在界面上圈一块、旁边弹一句解释的引导层：
 * 背景压暗，目标区域挖空并描边，气泡贴着目标放。
 */
@Composable
fun TourOverlay(
    steps: List<TourStep>,
    anchors: Map<String, Rect>,
    index: Int,
    onNext: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (index !in steps.indices) return
    val step = steps[index]
    val hole = anchors[step.anchor]
    val density = LocalDensity.current
    val config = LocalConfiguration.current
    val screenHeightPx = with(density) { config.screenHeightDp.dp.toPx() }
    val screenWidthPx = with(density) { config.screenWidthDp.dp.toPx() }
    val bubbleWidthPx = with(density) { 280.dp.toPx() }
    val bubbleWidth = 280.dp

    Box(
        modifier = modifier
            .fillMaxSize()
            // 引导层自己吃掉点击，避免透过气泡按到下面的页面
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(Color(0xB3000000))
                if (hole != null) {
                    val inset = 4.dp.toPx()
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(hole.left + inset, hole.top + inset),
                        size = Size(
                            (hole.width - inset * 2).coerceAtLeast(1f),
                            (hole.height - inset * 2).coerceAtLeast(1f),
                        ),
                        cornerRadius = CornerRadius(24.dp.toPx()),
                        blendMode = BlendMode.Clear,
                    )
                }
            }
            if (hole != null) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val inset = 4.dp.toPx()
                    drawRoundRect(
                        color = BrandIndigo,
                        topLeft = Offset(hole.left + inset, hole.top + inset),
                        size = Size(
                            (hole.width - inset * 2).coerceAtLeast(1f),
                            (hole.height - inset * 2).coerceAtLeast(1f),
                        ),
                        cornerRadius = CornerRadius(24.dp.toPx()),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }
            }
        }

        // 气泡位置：目标偏下就放上面，偏上就放下面
        val gap = with(density) { 18.dp.toPx() }
        val aboveReserve = with(density) { 180.dp.toPx() }
        val bubbleY = when {
            hole == null -> screenHeightPx / 2f - aboveReserve
            hole.center.y < screenHeightPx * 0.55f -> hole.bottom + gap
            else -> (hole.top - aboveReserve).coerceAtLeast(24f)
        }
        val bubbleX = when {
            hole == null -> with(density) { 24.dp.toPx() }
            else -> (hole.left).coerceIn(with(density) { 20.dp.toPx() }, (screenWidthPx - bubbleWidthPx - 20f).coerceAtLeast(0f))
        }

        Column(
            modifier = Modifier
                .offset { IntOffset(bubbleX.roundToInt(), bubbleY.roundToInt()) }
                .width(bubbleWidth)
                .clip(RoundedCornerShape(20.dp))
                .background(CardBg)
                .border(1.dp, StrokeSoft, RoundedCornerShape(20.dp))
                .padding(16.dp),
        ) {
            Text(
                "${index + 1}/${steps.size} · ${step.title}",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = BrandIndigo,
            )
            Spacer(Modifier.height(6.dp))
            Text(step.body, fontSize = 13.sp, color = TextPrimary, lineHeight = 20.sp)
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onSkip)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text("跳过", fontSize = 12.sp, color = Color(0xFF7A8098))
                }
                Spacer(Modifier.width(4.dp))
                Box(
                    modifier = Modifier
                        .background(BrandIndigo, RoundedCornerShape(50))
                        .clickable(onClick = onNext)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(
                        if (index == steps.lastIndex) "知道了" else "下一步",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                    )
                }
            }
        }
    }
}
