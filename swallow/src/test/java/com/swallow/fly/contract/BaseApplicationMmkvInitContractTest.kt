package com.swallow.fly.contract

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 回归防线：BaseApplication 在 attachBaseContext 阶段初始化 MMKV。
 *
 * 该阶段 Application 尚未 attach，`context.applicationContext` 恒为 null；
 * 若把 applicationContext 传给 MMKV.initialize，会因 getFilesDir() 空指针在真机启动即崩
 * （3.0.0-alpha01 在 DT50S/Android 11 上实测复现）。必须直接使用 attachBaseContext 传入的 base Context。
 */
class BaseApplicationMmkvInitContractTest {

    private fun source(): String =
        File("src/main/java/com/swallow/fly/base/BaseApplication.kt").readText()

    @Test
    fun `initMMKV 不得把 applicationContext 传给 MMKV`() {
        val src = source()
        assertFalse(
            "attachBaseContext 阶段 applicationContext 为 null，禁止 MMKV.initialize(context.applicationContext)",
            src.contains("MMKV.initialize(context.applicationContext)")
        )
        assertFalse(
            "禁止先把 applicationContext 取出再传给 MMKV.initialize",
            Regex("""MMKV\.initialize\(\s*[A-Za-z_][A-Za-z0-9_]*\.applicationContext""").containsMatchIn(src)
        )
    }

    @Test
    fun `initMMKV 必须以传入的 base Context 初始化 MMKV`() {
        val src = source()
        assertTrue(
            "initMMKV 应使用 attachBaseContext 传入的 context 初始化 MMKV",
            src.contains("MMKV.initialize(context)")
        )
    }

    @Test
    fun `initMMKV 仍在 attachBaseContext 中提前初始化且带幂等保护`() {
        val src = source()
        assertTrue("attachBaseContext 应调用 initMMKV", src.contains("initMMKV(base)"))
        assertTrue("应保留 MMKV.getRootDir 幂等判断", src.contains("MMKV.getRootDir().isNullOrEmpty()"))
    }
}
