package com.swallow.fly.contract

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * P0 回归防线（3.0.0-alpha03）：ARouterManager 不再硬编码 `TheRouter.isDebug = true`，
 * 必须由 FoundationConfig.isDebug 或显式重载参数注入（release 安全）。
 */
class ARouterManagerDebugContractTest {

    private fun source(): String =
        File("src/main/java/com/hsp/resource/router/ARouterManager.kt").readText()

    @Test
    fun `不得硬编码 TheRouter_isDebug 为 true`() {
        val src = source()
        assertFalse(
            "禁止 TheRouter.isDebug = true 硬编码",
            src.contains("TheRouter.isDebug = true")
        )
        assertTrue(
            "必须从参数 debug 赋值 TheRouter.isDebug",
            src.contains("TheRouter.isDebug = debug")
        )
    }

    @Test
    fun `init_Application 从 FoundationConfig 读取 isDebug 并保留重载`() {
        val src = source()
        assertTrue(
            "init(app) 必须读取 FoundationConfig.currentOrNull()?.isDebug ?: false",
            src.contains("FoundationConfig.currentOrNull()?.isDebug ?: false")
        )
        assertTrue(
            "必须新增显式 debug 重载 init(app, debug: Boolean)",
            Regex("""fun\s+init\(\s*app:\s*Application\s*,\s*debug:\s*Boolean\s*\)""").containsMatchIn(src)
        )
        // ABI 兼容：旧的单参 init(Application) 必须保留
        assertTrue(
            "必须保留 ABI 兼容的 init(app: Application)",
            Regex("""fun\s+init\(\s*app:\s*Application\s*\)""").containsMatchIn(src)
        )
    }
}
