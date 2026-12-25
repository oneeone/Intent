package com.oneeone.intent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 草稿生成失败的文案映射。
 *
 * 这几条锁的是「用户下一步能做什么」，不是服务端错误码分类：码再多，界面上只该出现
 * 重试、重新登录、换个说法这三类指引。
 */
class CompileFailureMessageTest {

    @Test
    fun `登录失效说重新登录`() {
        listOf("UNAUTHORIZED", "AUTH_REQUIRED", "TOKEN_EXPIRED").forEach { code ->
            assertEquals("登录状态失效了，重新登录后再试", compileFailureMessage(code))
        }
    }

    @Test
    fun `网络类失败说检查网络后重试`() {
        listOf("TIMEOUT", "MODEL_TIMEOUT", "NETWORK_ERROR", "UNAVAILABLE", "SERVICE_UNAVAILABLE").forEach { code ->
            assertEquals("连不上云端，检查网络后重试", compileFailureMessage(code))
        }
    }

    @Test
    fun `限流说等一会儿`() {
        assertEquals("请求太频繁，等一会儿再试", compileFailureMessage("RATE_LIMITED"))
    }

    @Test
    fun `读不懂说换个说法`() {
        listOf("BAD_REQUEST", "VALIDATION_ERROR", "INVALID_TEXT", "SCHEMA_INVALID").forEach { code ->
            assertEquals("这句话没读懂，换个说法试试", compileFailureMessage(code))
        }
    }

    @Test
    fun `服务端真实错误码都有面向用户的说法`() {
        // 对应 server/src/main/java/com/oneeone/intent/api/ErrorCode.java 里编译接口可能返回的码，
        // 不能落到 else 的「草稿生成失败：<CODE>」。
        assertEquals("和服务端的版本对不上，更新应用后再试", compileFailureMessage("SCHEMA_UNSUPPORTED"))
        assertEquals("这段描述里有不方便上传的内容，换个说法试试", compileFailureMessage("REDACTION_REQUIRED"))
        assertEquals("这段话太长了，精简一下再试", compileFailureMessage("CONTENT_TOO_LARGE"))
        assertEquals("云端这次没生成可用的草稿，再试一次", compileFailureMessage("MODEL_OUTPUT_INVALID"))
        assertEquals("云端出错了，稍后再试", compileFailureMessage("INTERNAL_ERROR"))
    }

    @Test
    fun `客户端无网络响应兜底不把技术码展示给用户`() {
        val text = compileFailureMessage("NETWORK_UNREACHABLE")
        assertEquals("连不上云端，检查网络后重试", text)
        assertFalse(text.contains("NETWORK_UNREACHABLE"))
    }

    @Test
    fun `未知码原样带出便于排查`() {
        assertEquals("草稿生成失败：UNKNOWN_CODE_42", compileFailureMessage("UNKNOWN_CODE_42"))
    }

    @Test
    fun `文案不含英文错误码以外的技术细节`() {
        val text = compileFailureMessage("TIMEOUT")
        assertFalse(text.contains("TIMEOUT"))
        assertTrue(text.length <= 20)
    }
}