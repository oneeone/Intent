package com.oneeone.intent

import com.oneeone.intent.network.CloudResult
import com.oneeone.intent.network.MockCloudGateway
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 登录验证码：下发的号码要合法，校验不过就不能放行。 */
class LoginCodeFlowTest {

    @Test
    fun `号码不合法不下发`() = runBlocking {
        val result = MockCloudGateway().requestLoginCode("138")
        assertTrue(result is CloudResult.Failure)
        assertEquals("PHONE_INVALID", (result as CloudResult.Failure).code)
    }

    @Test
    fun `正确号码可以下发`() = runBlocking {
        val result = MockCloudGateway().requestLoginCode("13800000000")
        assertTrue(result is CloudResult.Success)
    }

    @Test
    fun `演示码通过`() = runBlocking {
        val result = MockCloudGateway().loginWithCode("13800000000", MockCloudGateway.DEV_LOGIN_CODE)
        assertTrue(result is CloudResult.Success)
        assertEquals("13800000000", (result as CloudResult.Success).value)
    }

    @Test
    fun `错码不放行`() = runBlocking {
        val result = MockCloudGateway().loginWithCode("13800000000", "000000")
        assertTrue(result is CloudResult.Failure)
        assertEquals("CODE_INVALID", (result as CloudResult.Failure).code)
    }

    @Test
    fun `过期码不放行`() = runBlocking {
        val result = MockCloudGateway().loginWithCode("13800000000", "")
        assertEquals("CODE_INVALID", (result as CloudResult.Failure).code)
    }

    @Test
    fun `错误码都说人话`() {
        assertEquals("验证码不对，或者已经过期了", loginCodeFailureMessage("CODE_INVALID"))
        assertEquals("验证码过期了，重新获取一条", loginCodeFailureMessage("CODE_EXPIRED"))
        assertEquals("发得太频繁了，过一会儿再试", loginCodeFailureMessage("RATE_LIMITED"))
        assertEquals("连不上云端，检查一下网络再试", loginCodeFailureMessage("SERVICE_UNAVAILABLE"))
    }
}