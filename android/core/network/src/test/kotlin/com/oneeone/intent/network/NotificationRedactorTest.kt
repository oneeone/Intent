package com.oneeone.intent.network

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationRedactorTest {
    @Test
    fun `redacts phone otp bank card and amount`() {
        val result = NotificationRedactor().redact(
            title = "验证码：123456",
            content = "手机 13812345678 支付 ￥88.00 卡号 6222021234567890",
        )

        assertTrue(result.title.contains("[OTP]"))
        assertTrue(result.content.contains("[PHONE]"))
        assertTrue(result.content.contains("[BANK_CARD]"))
        assertTrue(result.content.contains("[AMOUNT]"))
        assertFalse(result.content.contains("13812345678"))
    }
}
