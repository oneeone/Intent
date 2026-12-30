package com.oneeone.intent.notification

import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.SensitiveSignal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationMapperTest {
    private val mapper = NotificationMapper(eventIdProvider = { "event-fixed" })

    @Test
    fun `missing optional fields map to safe contract defaults`() {
        val envelope = mapper.map(snapshot(title = null, content = null, channelId = "  "))

        assertEquals("", envelope.title)
        assertEquals("", envelope.content)
        assertNull(envelope.channelId)
        assertEquals(NotificationCategory.UNKNOWN, envelope.categoryHint)
        assertTrue(envelope.sensitiveSignals.isEmpty())
        assertFalse(envelope.hasOpenAction)
    }

    @Test
    fun `expanded text is preferred and values respect contract limits`() {
        val envelope = mapper.map(
            snapshot(
                notificationKey = "k".repeat(300),
                packageName = "p".repeat(220),
                channelId = "c".repeat(120),
                title = "  ${"题".repeat(130)}  ",
                content = "short",
                expandedContent = "  ${"正文".repeat(600)}  ",
            ),
        )

        assertEquals(256, envelope.notificationKey.length)
        assertEquals(200, envelope.packageName.length)
        assertEquals(100, envelope.channelId?.length)
        assertEquals(120, envelope.title.length)
        assertEquals(1000, envelope.content.length)
        assertTrue(envelope.content.startsWith("正文"))
    }

    @Test
    fun `text lines provide a fallback when regular content is missing`() {
        val envelope = mapper.map(
            snapshot(
                content = " ",
                textLines = listOf("第一行", " ", "第二行"),
                summaryText = "摘要",
            ),
        )

        assertEquals("第一行\n第二行", envelope.content)
    }

    @Test
    fun `otp signal takes precedence over platform message category`() {
        val envelope = mapper.map(
            snapshot(
                content = "您的验证码为 [OTP]",
                androidCategory = "msg",
            ),
        )

        assertEquals(NotificationCategory.OTP, envelope.categoryHint)
        assertTrue(SensitiveSignal.OTP in envelope.sensitiveSignals)
    }

    @Test
    fun `finance text maps to protected category and signals`() {
        val envelope = mapper.map(
            snapshot(content = "银行卡发生一笔金额为 ￥200 的交易"),
        )

        assertEquals(NotificationCategory.FINANCE, envelope.categoryHint)
        assertTrue(SensitiveSignal.BANK_CARD in envelope.sensitiveSignals)
        assertTrue(SensitiveSignal.AMOUNT in envelope.sensitiveSignals)
    }

    @Test
    fun `phone id card and order id signals are detected`() {
        val envelope = mapper.map(
            snapshot(
                content = "联系电话 13812345678，身份证 11010519491231002X，订单号 ABCD-123456",
            ),
        )

        assertTrue(SensitiveSignal.PHONE in envelope.sensitiveSignals)
        assertTrue(SensitiveSignal.ID_CARD in envelope.sensitiveSignals)
        assertTrue(SensitiveSignal.ORDER_ID in envelope.sensitiveSignals)
    }

    @Test
    fun `platform and keyword hints cover normal notification categories`() {
        assertEquals(
            NotificationCategory.HUMAN_MESSAGE,
            mapper.map(snapshot(androidCategory = "msg", content = "晚点见")).categoryHint,
        )
        assertEquals(
            NotificationCategory.SYSTEM,
            mapper.map(snapshot(androidCategory = "sys", content = "系统更新")).categoryHint,
        )
        assertEquals(
            NotificationCategory.LOGISTICS,
            mapper.map(snapshot(content = "包裹已到达取件站")).categoryHint,
        )
        assertEquals(
            NotificationCategory.PROMOTION,
            mapper.map(snapshot(content = "限时优惠，点击领券")).categoryHint,
        )
    }

    @Test
    fun `invalid source identifiers and time fall back without breaking contract`() {
        val envelope = mapper.map(
            snapshot(
                notificationKey = " ",
                packageName = " ",
                postedAtEpochMillis = -1,
            ),
        )

        assertEquals("android|unknown", envelope.notificationKey)
        assertEquals("unknown.package", envelope.packageName)
        assertEquals(0, envelope.postedAtEpochMillis)
    }

    @Test
    fun `source notification key uses the documented android format`() {
        val key = mapper.stableNotificationKey(
            sourceKey = "0|com.example.chat|42|message|10001",
            packageName = "com.example.chat",
            userId = 0,
            notificationId = 42,
            tag = "message",
        )

        assertEquals("android|0|com.example.chat|42|message|10001", key)
    }

    @Test
    fun `fallback notification key is stable and excludes posting time`() {
        val first = mapper.stableNotificationKey(
            sourceKey = null,
            packageName = "com.example.chat",
            userId = 0,
            notificationId = 42,
            tag = "message",
        )
        val repeated = mapper.stableNotificationKey(
            sourceKey = " ",
            packageName = "com.example.chat",
            userId = 0,
            notificationId = 42,
            tag = "message",
        )

        assertEquals("android|com.example.chat|0|42|message", first)
        assertEquals(first, repeated)
    }

    private fun snapshot(
        notificationKey: String = "android|source|key",
        packageName: String = "com.example.source",
        channelId: String? = null,
        postedAtEpochMillis: Long = FIXED_TIME,
        title: String? = "标题",
        content: String? = "正文",
        expandedContent: String? = null,
        summaryText: String? = null,
        textLines: List<String> = emptyList(),
        androidCategory: String? = null,
        hasOpenAction: Boolean = false,
    ) = RawNotificationSnapshot(
        notificationKey = notificationKey,
        packageName = packageName,
        channelId = channelId,
        postedAtEpochMillis = postedAtEpochMillis,
        title = title,
        content = content,
        expandedContent = expandedContent,
        summaryText = summaryText,
        textLines = textLines,
        androidCategory = androidCategory,
        hasOpenAction = hasOpenAction,
    )

    private companion object {
        const val FIXED_TIME = 1_764_561_600_000L
    }
}
