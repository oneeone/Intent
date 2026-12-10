package com.oneeone.intent

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * 只在 debug 变体里注册：接收 adb 广播进来的文字（支持中文），交给界面填进新建规则页。
 *
 * adb shell am broadcast -a com.oneeone.intent.DEBUG_TEXT --es msg '要填的中文'
 */
class DebugTextReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val msg = intent.getStringExtra("msg") ?: return
        DebugInput.text.value = msg
    }
}
