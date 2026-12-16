package com.oneeone.intent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 身份到库文件名的映射：每个账号一个文件，文件名不能撞、也不能带路径分隔符。 */
class AccountStoresTest {

    @Test
    fun `手机号身份直接用号码做文件名`() {
        assertEquals("intent_13800138000.db", accountDatabaseName("13800138000"))
    }

    @Test
    fun `未登录与空白身份都落到 guest 文件`() {
        assertEquals("intent_guest.db", accountDatabaseName("guest"))
        assertEquals("intent_guest.db", accountDatabaseName(""))
        assertEquals("intent_guest.db", accountDatabaseName("   "))
    }

    @Test
    fun `手机号前后空格不影响文件名`() {
        assertEquals(accountDatabaseName("13800138000"), accountDatabaseName(" 13800138000 "))
    }

    @Test
    fun `路径分隔符与点号不会留在文件名里`() {
        val slash = accountDatabaseName("a/b\\c")
        val dot = accountDatabaseName("../a.b")
        assertTrue(slash.startsWith("intent_a_b_c"))
        assertTrue(dot.startsWith("intent_a_b"))
        assertTrue(!slash.contains("/") && !slash.contains("\\") && !slash.dropLast(3).contains("."))
        assertTrue(!dot.contains("/") && !dot.dropLast(3).contains("."))
        assertTrue(slash.endsWith(".db") && dot.endsWith(".db"))
    }

    @Test
    fun `中文昵称也能成为合法文件名且互不相同`() {
        val ming = accountDatabaseName("小明")
        val hong = accountDatabaseName("小红")
        assertTrue(ming.startsWith("intent_user_"))
        assertNotEquals(ming, hong)
    }

    @Test
    fun `不同身份不会落到同一个文件`() {
        assertNotEquals(accountDatabaseName("guest"), accountDatabaseName("13800138000"))
        assertNotEquals(accountDatabaseName("13800138000"), accountDatabaseName("13800138001"))
    }
}