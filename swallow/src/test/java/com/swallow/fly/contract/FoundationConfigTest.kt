package com.swallow.fly.contract

import com.swallow.fly.base.app.config.FoundationConfig
import com.swallow.fly.base.app.config.GlobalConfigModule
import com.swallow.fly.http.crypto.CryptoProvider
import com.swallow.fly.http.crypto.NoOpCryptoProvider
import com.swallow.fly.http.error.DefaultErrorMapper
import com.swallow.fly.http.error.HttpError
import com.swallow.fly.http.error.NoOpErrorDisplayStrategy
import okhttp3.Interceptor
import okhttp3.Response
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * P1 契约测试（3.0.0-alpha03）：FoundationConfig 不可变 Builder + 单一快照安装。
 */
class FoundationConfigTest {

    private class DummyInterceptor(private val tag: String) : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            chain.request().newBuilder().header("X-Test", tag).build()
            return chain.proceed(chain.request())
        }
    }

    @After
    fun tearDown() {
        FoundationConfig.resetForTest()
    }

    @Test
    fun `build 未配置 BaseUrl 时必须明确失败 不再回落到 github`() {
        val ex = assertThrows(IllegalStateException::class.java) {
            FoundationConfig.builder().build()
        }
        assertTrue("错误信息应给出可操作指引", ex.message!!.contains("BaseUrl"))
        assertFalse("不得再回落到第三方默认地址", ex.message!!.contains("github"))
    }

    @Test
    fun `源码中不得残留 github 默认 URL`() {
        listOf(
            "src/main/java/com/swallow/fly/base/app/config/FoundationConfig.kt",
            "src/main/java/com/swallow/fly/base/app/config/GlobalConfigModule.kt",
            "../foundation-legacy-compat/src/main/java/com/swallow/fly/base/app/config/GlobalConfiguration.kt"
        ).forEach { path ->
            val src = File(path).readText()
            assertFalse("$path 仍包含 api.github.com 默认值", src.contains("api.github.com"))
        }
    }

    @Test
    fun `build 产出不可变快照 默认值安全且正确`() {
        val cfg = FoundationConfig.builder()
            .baseurl("https://example.invalid/")
            .build()

        assertEquals("https://example.invalid/", cfg.resolveHttpUrl().toString())
        assertEquals(false, cfg.isDebug)
        assertSame(NoOpCryptoProvider, cfg.cryptoProvider)
        assertTrue(cfg.errorMapper is DefaultErrorMapper)
        assertSame(NoOpErrorDisplayStrategy, cfg.errorDisplayStrategy)
        assertEquals("none", cfg.cryptoProvider.algorithm)
        assertTrue(cfg.interceptors.isEmpty())
        assertNotNull(cfg.printHttpLogLevel)
        assertNotNull(cfg.formatPrinter)
    }

    @Test
    fun `addInterceptor 为累加语义且 build 后与 Builder 隔离`() {
        val builder = FoundationConfig.builder()
            .baseurl("https://example.invalid/")
            .addInterceptor(DummyInterceptor("a"))
            .addInterceptor(DummyInterceptor("b"))
            .isDebug(true)
        val snapshot = builder.build()
        // 快照之后再改 Builder 不得影响已构建快照
        builder.addInterceptor(DummyInterceptor("c"))
        builder.isDebug(false)

        assertEquals(2, snapshot.interceptors.size)
        assertTrue("快照 isDebug 应固定为 true", snapshot.isDebug)
        assertEquals(3, builder.build().interceptors.size)
        assertFalse(builder.build().isDebug)
    }

    @Test
    fun `install 原子替换 current 并可 resetForTest`() {
        assertThrows(IllegalStateException::class.java) { FoundationConfig.current() }
        assertEquals(false, FoundationConfig.isDebugEnabled())

        val cfg = FoundationConfig.builder()
            .baseurl("https://example.invalid/")
            .isDebug(true)
            .build()
        FoundationConfig.install(cfg)

        assertSame(cfg, FoundationConfig.current())
        assertEquals(true, FoundationConfig.isDebugEnabled())

        FoundationConfig.resetForTest()
        assertThrows(IllegalStateException::class.java) { FoundationConfig.current() }
    }

    @Test
    fun `GlobalConfigModule 兼容 Builder 委托到 FoundationConfig 快照`() {
        GlobalConfigModule.builder()
            .baseurl("https://example.invalid/")
            .isDebug(true)
            .cryptoProvider(RecordingCryptoProvider())
            .errorDisplayStrategy { /* no-op */ }
            .apply { GlobalConfigModule.getInstance(this) }

        val cfg = FoundationConfig.current()
        assertEquals("https://example.invalid/", cfg.resolveHttpUrl().toString())
        assertTrue(cfg.isDebug)
        assertEquals("recording", cfg.cryptoProvider.algorithm)
    }

    private class RecordingCryptoProvider : CryptoProvider {
        override val algorithm: String = "recording"
        override fun encrypt(plain: ByteArray): ByteArray = plain
        override fun decrypt(cipher: ByteArray): ByteArray = cipher
    }
}
