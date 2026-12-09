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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val BrandIndigo = Color(0xFF4A5BC4)
private val TextPrimary = Color(0xFF161826)
private val TextSecondary = Color(0xFF7A8098)

/**
 * 启动画面：圆弧与 C 一起转满一圈后停在正位，然后交给外层做淡出，
 * 让首页是"淡进来"的，而不是硬切。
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

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFFF8F9FE), Color(0xFFEAEEFA)))),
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
                Text(
                    text = "c",
                    fontSize = 96.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Serif,
                    color = BrandIndigo,
                    modifier = Modifier.graphicsLayer {
                        alpha = contentAlpha.value
                    },
                )
            }
            Spacer(Modifier.height(34.dp))
            Text("Intent", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
        }
    }
}









