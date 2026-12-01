package com.oneeone.intent.network

data class RedactedNotification(val title: String, val content: String)

class NotificationRedactor {
    fun redact(title: String, content: String): RedactedNotification = RedactedNotification(
        title = redactText(title).take(120),
        content = redactText(content).take(500),
    )

    private fun redactText(value: String): String = value
        .replace(Regex("(?<!\\d)1[3-9]\\d{9}(?!\\d)"), "[PHONE]")
        .replace(Regex("(?<!\\d)\\d{16,19}(?!\\d)"), "[BANK_CARD]")
        .replace(Regex("(?i)(验证码|otp|动态码)[：: ]*\\d{4,8}"), "[OTP]")
        .replace(Regex("[¥￥$]\\s*\\d+(?:\\.\\d{1,2})?"), "[AMOUNT]")
}
