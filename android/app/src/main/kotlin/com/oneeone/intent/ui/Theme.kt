package com.oneeone.intent.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.oneeone.intent.model.DecisionAction

val BrandIndigo = Color(0xFF4A5BC4)
val BrandTeal = Color(0xFF0EA08A)
val AlertOrange = Color(0xFFE8642F)
val SilentSlate = Color(0xFF64739B)
val ProtectGreen = Color(0xFF0E9B7E)
val SurfaceSoft = Color(0xFFF3F5FA)
val BgPage = Color(0xFFF5F6FB)
val StrokeSoft = Color(0xFFEBEDF5)
val TextPrimary = Color(0xFF161826)
val TextSecondary = Color(0xFF7A8098)
val DividerSoft = Color(0xFFEBEDF5)

private val IntentColorScheme = lightColorScheme(
    primary = BrandIndigo,
    onPrimary = Color.White,
    secondary = BrandTeal,
    onSecondary = Color.White,
    background = BgPage,
    surface = Color.White,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceSoft,
    onSurfaceVariant = TextSecondary,
    error = Color(0xFFC0392B),
)

private val IntentTypography = Typography().run {
    copy(
        headlineMedium = headlineMedium.copy(
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.4).sp,
        ),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold),
        bodyMedium = bodyMedium.copy(lineHeight = 20.sp),
    )
}

@Composable
fun IntentTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = IntentColorScheme,
        typography = IntentTypography,
        content = content,
    )
}

/** 动作语义色：与共享契约里的五个 DecisionAction 一一对应。 */
fun actionColor(action: DecisionAction): Color = when (action) {
    DecisionAction.PROTECT -> ProtectGreen
    DecisionAction.ALERT -> AlertOrange
    DecisionAction.SILENCE -> SilentSlate
    DecisionAction.ARCHIVE -> BrandIndigo
    DecisionAction.DEFER -> Color(0xFF8A6BBE)
}

fun actionLabel(action: DecisionAction): String = when (action) {
    DecisionAction.PROTECT -> "保护"
    DecisionAction.ALERT -> "提醒"
    DecisionAction.SILENCE -> "静默"
    DecisionAction.ARCHIVE -> "收纳"
    DecisionAction.DEFER -> "延后"
}
