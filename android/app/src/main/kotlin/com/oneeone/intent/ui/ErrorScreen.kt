package com.oneeone.intent.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.oneeone.intent.feature.common.IntentErrorState

/**
 * 一次性的错误状态：什么时候弹、因为什么、能不能重试。
 *
 * 只带文案和「有没有重试」，不带异常对象：页面不该拿到堆栈，也不该自己判断
 * 这个失败属于哪一类。
 */
data class AppError(
    val title: String,
    val message: String,
    val retryLabel: String? = null,
)

/**
 * 兜底错误页。
 *
 * 用在核心链路起不来的场合（比如本地库打不开）：讲清发生了什么、数据会怎样，
 * 再给「重试」和「先继续用」两个出口，而不是留一个白屏或一句 toast。
 * 外观走 [IntentErrorState]，和列表页的局部错误保持一致。
 */
@Composable
fun ErrorScreen(
    error: AppError,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(BgPage),
        contentAlignment = Alignment.Center,
    ) {
        IntentErrorState(
            title = error.title,
            message = error.message,
            retryLabel = error.retryLabel,
            onRetry = onRetry,
            secondaryLabel = "先继续用",
            onSecondary = onDismiss,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}