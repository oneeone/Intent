package com.oneeone.intent.feature.common

/**
 * 主题开关的跨模块载体。
 *
 * app 模块里的 UiPalette 管整站配色，但 feature 模块各自持有一套写死的色值，
 * 不能反向依赖 app，所以用这个朴素开关通知它们：进页面时按当前值取色即可。
 */
object PaletteFlags {
    @Volatile
    var dark: Boolean = false

    /** 当前主色 ARGB，feature 模块的按钮/选中态跟着它走。 */
    @Volatile
    var accentArgb: Int = 0xFF4A5BC4.toInt()
}