package com.oneeone.intent.feature.common

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import com.oneeone.intent.model.DecisionAction

/**
 * 全站共用的矢量图标。
 *
 * material-icons-core 只有几十个基础图标，AI、静默、延后、收纳这些语义没有合适的，
 * 之前只能拿星星、列表凑数；这里按 Material 的 24dp 网格补上，app 和各 feature 模块共用一套。
 */
object IntentIcons {
    /** AI 助手：一大两小的星芒。 */
    val Sparkle: ImageVector by lazy {
        material(
            "Sparkle",
            "M19,9l1.25,-2.75L23,5l-2.75,-1.25L19,1l-1.25,2.75L15,5l2.75,1.25L19,9z" +
                "M11.5,9.5L9,4L6.5,9.5L1,12l5.5,2.5L9,20l2.5,-5.5L17,12L11.5,9.5z" +
                "M19,15l-1.25,2.75L15,19l2.75,1.25L19,23l1.25,-2.75L23,19l-2.75,-1.25L19,15z",
        )
    }

    /** 保护：带对勾的盾牌。 */
    val Shield: ImageVector by lazy {
        material(
            "Shield",
            "M12,1L3,5v6c0,5.55 3.84,10.74 9,12 5.16,-1.26 9,-6.45 9,-12V5l-9,-4z" +
                "M10,17l-4,-4 1.41,-1.41L10,14.17l6.59,-6.59L18,9l-8,8z",
        )
    }

    /** 提醒：两侧带响铃弧线的铃铛。 */
    val BellRing: ImageVector by lazy {
        material(
            "BellRing",
            "M7.58,4.08L6.15,2.65C3.75,4.48 2.17,7.3 2.03,10.5h2c0.15,-2.65 1.51,-4.97 3.55,-6.42z" +
                "M19.97,10.5h2c-0.15,-3.2 -1.73,-6.02 -4.13,-7.85l-1.42,1.43c2.02,1.45 3.39,3.77 3.55,6.42z" +
                "M18,16v-5c0,-3.07 -1.63,-5.64 -4.5,-6.32V4c0,-0.83 -0.67,-1.5 -1.5,-1.5s-1.5,0.67 -1.5,1.5v0.68" +
                "C7.64,5.36 6,7.92 6,11v5l-2,2v1h16v-1l-2,-2z" +
                "M12,22c1.11,0 2,-0.89 2,-2h-4c0,1.11 0.89,2 2,2z",
        )
    }

    /** 静默：被划掉的铃铛。铃铛本体直接叠一条斜杠，小尺寸下也能认出来。 */
    val BellOff: ImageVector by lazy {
        material(
            "BellOff",
            "M12,22c1.11,0 2,-0.89 2,-2h-4c0,1.11 0.89,2 2,2z" +
                "M18,16v-5c0,-3.07 -1.63,-5.64 -4.5,-6.32V4c0,-0.83 -0.67,-1.5 -1.5,-1.5s-1.5,0.67 -1.5,1.5v0.68" +
                "C7.64,5.36 6,7.92 6,11v5l-2,2v1h16v-1l-2,-2z" +
                "M3.4,1.9L1.9,3.4L20.6,22.1L22.1,20.6z",
        )
    }

    /** 收纳：收件箱托盘。 */
    val Inbox: ImageVector by lazy {
        material(
            "Inbox",
            "M19,3H4.99c-1.11,0 -1.98,0.89 -1.98,2L3,19c0,1.1 0.88,2 1.99,2H19c1.1,0 2,-0.9 2,-2V5c0,-1.11 -0.9,-2 -2,-2z" +
                "M19,15h-4c0,1.66 -1.35,3 -3,3s-3,-1.34 -3,-3H4.99V5H19v10z",
        )
    }

    /** 延后：时钟。 */
    val Clock: ImageVector by lazy {
        material(
            "Clock",
            "M11.99,2C6.47,2 2,6.48 2,12s4.47,10 9.99,10C17.52,22 22,17.52 22,12S17.52,2 11.99,2z" +
                "M12,20c-4.42,0 -8,-3.58 -8,-8s3.58,-8 8,-8 8,3.58 8,8 -3.58,8 -8,8z" +
                "M12.5,7H11v6l5.25,3.15 0.75,-1.23 -4.5,-2.67z",
        )
    }
}

/** 动作语义图标：五个动作一套，首页与规则页共用，避免两处各自映射。 */
fun actionIcon(action: DecisionAction): ImageVector = when (action) {
    DecisionAction.PROTECT -> IntentIcons.Shield
    DecisionAction.ALERT -> IntentIcons.BellRing
    DecisionAction.SILENCE -> IntentIcons.BellOff
    DecisionAction.ARCHIVE -> IntentIcons.Inbox
    DecisionAction.DEFER -> IntentIcons.Clock
}

private fun material(name: String, pathData: String): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = addPathNodes(pathData),
        fill = SolidColor(Color.Black),
    ).build()