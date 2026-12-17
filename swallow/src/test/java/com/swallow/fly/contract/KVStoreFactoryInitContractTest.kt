package com.swallow.fly.contract

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * P0 回归防线（3.0.0-alpha03）：KVStoreFactory.ensureInitialized 不得把 `context.applicationContext`
 * 直接传给 `MMKV.initialize(...)`。
 *
 * 背景：`applicationContext` 在 `attachBaseContext` 阶段可能为 null，`MMKV.initialize(null)`
 * 会在 `getFilesDir()` 触发 NPE（alpha01 真机 Blocker 的同类路径；BaseApplication 已修，
 * 这里锁定第二个入口 KVStoreFactory）。
 */
class KVStoreFactoryInitContractTest {

    private fun source(): String =
        File("src/main/java/com/swallow/fly/storage/KVStoreFactory.kt").readText()

    @Test
    fun `ensureInitialized 不得直接把 applicationContext 传给 MMKV`() {
        val src = source()
        assertFalse(
            "禁止 MMKV.initialize(context.applicationContext)（attachBaseContext 阶段可能为 null）",
            src.contains("MMKV.initialize(context.applicationContext)")
        )
        assertFalse(
            "禁止把任何 *.applicationContext 直接作为 MMKV.initialize 的参数",
            Regex("""MMKV\.initialize\(\s*[A-Za-z_][A-Za-z0-9_]*\.applicationContext\s*\)""")
                .containsMatchIn(src)
        )
    }

    @Test
    fun `ensureInitialized 使用 applicationContext 兜底 并保留幂等保护`() {
        val src = source()
        assertTrue(
            "应使用 `context.applicationContext ?: context` 兜底",
            src.contains("context.applicationContext ?: context")
        )
        assertTrue("应保留 getRootDir 判空幂等保护", src.contains("MMKV.getRootDir().isNullOrEmpty()"))
        assertTrue("应保留 synchronized 双重检查", src.contains("synchronized(this)"))
    }
}
