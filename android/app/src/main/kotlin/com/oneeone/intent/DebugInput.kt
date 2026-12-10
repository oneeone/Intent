package com.oneeone.intent

import kotlinx.coroutines.flow.MutableStateFlow

/**
 * 仅调试用的文字通道：debug 包的 DebugTextReceiver 收到广播后写这里，
 * MainActivity 消费后带进新建规则页。release 包没有任何写入方，永远为 null。
 */
object DebugInput {
    val text = MutableStateFlow<String?>(null)
}
