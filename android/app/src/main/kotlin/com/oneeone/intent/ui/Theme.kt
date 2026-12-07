package com.oneeone.intent.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.oneeone.intent.model.DecisionAction

/** 主题状态的唯一来源：页面颜色都从这里取值，改值即整站换肤。 */
object UiPalette {
    var dark by mutableStateOf(false)

    /** 当前主色（ARGB）。预设色卡和取色盘最后都写进这里。 */
    var accentArgb by mutableIntStateOf(0xFF4A5BC4.toInt())
}

/** 色卡初始的 5 个颜色：用过的颜色排一队，取新的就把最旧的挤掉。 */
val DefaultAccentHistory: List<Int> = listOf(
    0xFF4A5BC4.toInt(),
    0xFF0EA08A.toInt(),
    0xFFB8582F.toInt(),
    0xFF8A6BBE.toInt(),
    0xFF2F7FA8.toInt(),
)

/** 主色：标志、按钮、选中态、保护卡、登录页都吃这一个色。 */
val BrandIndigo: Color
    get() = Color(UiPalette.accentArgb)

/** 主色压深，给浅底胶囊上的文字用。 */
val BrandDeep: Color
    get() = lerp(Color(UiPalette.accentArgb), Color.Black, 0.34f)

/** 主色三段渐变（浅—本色—深），给大卡片和页头用。 */
fun accentGradient(): List<Color> {
    val base = BrandIndigo
    return listOf(
        lerp(base, Color.White, 0.24f),
        base,
        lerp(base, Color.Black, 0.32f),
    )
}

val BrandTeal = Color(0xFF0EA08A)
val AlertOrange = Color(0xFFE8642F)
val SilentSlate = Color(0xFF64739B)
val ProtectGreen = Color(0xFF0E9B7E)

/** 页面底色 / 卡片底色 / 输入区底色，跟着白天夜里切换。 */
val BgPage: Color
    get() = if (UiPalette.dark) Color(0xFF101219) else Color(0xFFF5F6FB)

val CardBg: Color
    get() = if (UiPalette.dark) Color(0xFF1B1E28) else Color.White

val SurfaceSoft: Color
    get() = if (UiPalette.dark) Color(0xFF232733) else Color(0xFFF3F5FA)

val StrokeSoft: Color
    get() = if (UiPalette.dark) Color(0xFF2A2F3C) else Color(0xFFEBEDF5)

val TextPrimary: Color
    get() = if (UiPalette.dark) Color(0xFFEDEFF6) else Color(0xFF161826)

val TextSecondary: Color
    get() = if (UiPalette.dark) Color(0xFF9AA1B4) else Color(0xFF7A8098)

val DividerSoft: Color
    get() = if (UiPalette.dark) Color(0xFF2A2F3C) else Color(0xFFEBEDF5)

private val IntentColorScheme = lightColorScheme(
    primary = Color(0xFF4A5BC4),
    onPrimary = Color.White,
    secondary = BrandTeal,
    onSecondary = Color.White,
    background = Color(0xFFF5F6FB),
    surface = Color.White,
    onSurface = Color(0xFF161826),
    surfaceVariant = Color(0xFFF3F5FA),
    onSurfaceVariant = Color(0xFF7A8098),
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
