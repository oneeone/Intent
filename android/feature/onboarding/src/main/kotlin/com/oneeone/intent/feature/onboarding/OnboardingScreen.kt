package com.oneeone.intent.feature.onboarding

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneeone.intent.feature.common.IntentIcons
import com.oneeone.intent.feature.common.PaletteFlags
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val BrandIndigo: Color
    get() = Color(PaletteFlags.accentArgb)
private val TextPrimary: Color
    get() = if (PaletteFlags.dark) Color(0xFFEDEFF6) else Color(0xFF161826)
private val TextSecondary: Color
    get() = if (PaletteFlags.dark) Color(0xFF9AA1B4) else Color(0xFF7A8098)

/**
 * 启动画面：圆弧转满一圈后停在正位，中间是盾牌星芒标志，然后交给外层做淡出，
 * 让首页是"淡进来"的，而不是硬切。底色跟着日/夜主题走，夜里不会闪一下白屏。
 */
@Composable
fun OnboardingScreen(onContinue: () -> Unit, modifier: Modifier = Modifier) {
    val spin = remember { Animatable(0f) }
    val arcSweep = remember { Animatable(0f) }
    val contentAlpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        launch { arcSweep.animateTo(300f, tween(1100, easing = FastOutSlowInEasing)) }
        launch { contentAlpha.animateTo(1f, tween(420, easing = LinearEasing)) }
        spin.animateTo(360f, tween(1100, easing = FastOutSlowInEasing))
        delay(620)
        onContinue()
    }

    val background = if (PaletteFlags.dark) {
        listOf(Color(0xFF151926), Color(0xFF0C0E15))
    } else {
        listOf(Color(0xFFF8F9FE), Color(0xFFEAEEFA))
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(background)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 30.dp)
                .graphicsLayer { alpha = contentAlpha.value },
        ) {
            Box(
                modifier = Modifier.size(148.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { rotationZ = spin.value },
                ) {
                    val stroke = 9.dp.toPx()
                    drawArc(
                        color = BrandIndigo,
                        startAngle = -90f,
                        sweepAngle = arcSweep.value,
                        useCenter = false,
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                        topLeft = Offset(stroke / 2f, stroke / 2f),
                        size = Size(size.width - stroke, size.height - stroke),
                    )
                }
                Icon(
                    imageVector = IntentIcons.Shield,
                    contentDescription = null,
                    tint = BrandIndigo,
                    modifier = Modifier.size(64.dp),
                )
            }
            Spacer(Modifier.height(34.dp))
            Text("Intent", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Spacer(Modifier.height(8.dp))
            Text("读懂你的通知，按你的规则处理", fontSize = 13.sp, color = TextSecondary)
        }
    }
}