package com.oneeone.intent.ui

import android.graphics.Color as AndroidColor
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * 背景色卡：最近用过的 5 个颜色，右侧是取色盘入口。
 * 取色盘确认后，新色进队列末尾、最旧的一个被挤掉，所以这一排永远是最新的 5 个。
 * 值统一用 ARGB int，和 UiPalette.accentArgb 对齐。
 */
@Composable
fun AccentDots(
    history: List<Int>,
    current: Int,
    onPick: (Int) -> Unit,
    onCustom: (Int) -> Unit,
) {
    var showWheel by remember { mutableStateOf(false) }

    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        history.take(5).forEach { argb ->
            ColorDot(color = Color(argb), selected = argb == current) { onPick(argb) }
        }
        // 取色盘入口：彩虹小圆钮，和色点同一行
        Box(
            modifier = Modifier
                .size(26.dp)
                .clickable { showWheel = true },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.sweepGradient(
                            listOf(
                                Color(0xFFE5453C),
                                Color(0xFFE8A33C),
                                Color(0xFF4CBF6A),
                                Color(0xFF3C8FE5),
                                Color(0xFF8A5BE0),
                                Color(0xFFE5453C),
                            ),
                        ),
                        CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(CardBg),
                )
            }
        }
    }

    if (showWheel) {
        ColorWheelDialog(
            current = current,
            onDismiss = { showWheel = false },
            onConfirm = {
                onCustom(it)
                showWheel = false
            },
        )
    }
}

/** 一个色点：26dp 的手点区域里放 20dp 圆点，避免点偏。 */
@Composable
private fun ColorDot(color: Color, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(26.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .border(2.dp, if (selected) color else Color.Transparent, CircleShape)
                .padding(2.dp)
                .clip(CircleShape)
                .background(color),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(10.dp),
                )
            }
        }
    }
}
/** 取色盘：点圆盘选色，也可以随机一个。 */
@Composable
private fun ColorWheelDialog(
    current: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val hsv = remember(current) {
        FloatArray(3).also { AndroidColor.colorToHSV(current, it) }
    }
    var hue by remember(current) { mutableFloatStateOf(hsv[0]) }
    var saturation by remember(current) { mutableFloatStateOf(hsv[1]) }
    // 圆盘是满亮度画的，所以刚开始先按当前色的亮度显示，点一下再满亮
    var value by remember(current) { mutableFloatStateOf(hsv[2]) }

    val picked = Color.hsv(hue, saturation, value)
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = { Text("取色卡", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "点圆盘取色，或者让它随机挑一个",
                    fontSize = 12.sp,
                    color = TextSecondary,
                )
                Spacer(Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .size(210.dp)
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                val radius = size.width / 2f
                                val cx = size.width / 2f
                                val cy = size.height / 2f
                                val dx = offset.x - cx
                                val dy = offset.y - cy
                                var angle = (Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f + 360f) % 360f
                                if (angle < 0) angle += 360f
                                hue = angle
                                saturation = (hypot(dx, dy) / radius).coerceIn(0f, 1f)
                                value = 1f
                            }
                        },
                ) {
                    Canvas(modifier = Modifier.size(210.dp)) {
                        val r = size.minDimension / 2f
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val segments = 90
                        val sweep = 360f / segments
                        for (i in 0 until segments) {
                            drawArc(
                                color = Color.hsv(i * sweep, 1f, 1f),
                                startAngle = i * sweep - 90f,
                                sweepAngle = sweep + 1.2f,
                                useCenter = true,
                                topLeft = Offset(center.x - r, center.y - r),
                                size = Size(r * 2, r * 2),
                            )
                        }
                        // 中心往白里走 = 饱和度降低
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color.White, Color.White.copy(alpha = 0f)),
                                center = center,
                                radius = r,
                            ),
                            radius = r,
                            center = center,
                        )
                        // 当前选中的位置画个小圈
                        val rad = Math.toRadians((hue - 90f).toDouble())
                        val dot = Offset(
                            center.x + (cos(rad) * saturation * r).toFloat(),
                            center.y + (sin(rad) * saturation * r).toFloat(),
                        )
                        drawCircle(Color.White, radius = 11f, center = dot)
                        drawCircle(Color(0x66000000), radius = 11f, center = dot, style = Stroke(width = 2.5f))
                        drawCircle(picked, radius = 8f, center = dot)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(picked)
                            .border(1.dp, StrokeSoft, CircleShape),
                    )
                    Spacer(Modifier.size(10.dp))
                    Text(
                        text = String.format(Locale.US, "#%06X", picked.toArgb() and 0xFFFFFF),
                        fontSize = 13.sp,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                        color = TextPrimary,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceSoft)
                        .clickable {
                            hue = Random.nextInt(0, 360).toFloat()
                            saturation = Random.nextDouble(0.55, 1.0).toFloat()
                            value = 1f
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text("随机一个", fontSize = 13.sp, color = BrandIndigo, fontWeight = FontWeight.Medium)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(picked.toArgb()) }) {
                Text("确定", color = BrandIndigo, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = TextSecondary)
            }
        },
    )
}
