package com.oneeone.intent.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.oneeone.intent.model.DecisionAction

val BrandIndigo = Color(0xFF3B4BA8)
val BrandTeal = Color(0xFF0F9D82)
val AlertOrange = Color(0xFFE0602A)
val SilentSlate = Color(0xFF5A6A8A)
val ProtectGreen = Color(0xFF118A72)
val SurfaceSoft = Color(0xFFF4F5FA)
val TextPrimary = Color(0xFF1B1D2B)
val TextSecondary = Color(0xFF6B7086)
val DividerSoft = Color(0xFFE7E9F2)

private val IntentColorScheme = lightColorScheme(
    primary = BrandIndigo,
    onPrimary = Color.White,
    secondary = BrandTeal,
    onSecondary = Color.White,
    background = Color(0xFFFBFBFD),
    surface = Color.White,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceSoft,
    onSurfaceVariant = TextSecondary,
    error = Color(0xFFC0392B),
)

@Composable
fun IntentTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = IntentColorScheme,
        typography = Typography(),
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
