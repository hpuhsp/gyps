package com.swallow.fly.contract

import com.swallow.fly.base.app.config.FoundationConfig
import com.swallow.fly.base.repository.BaseRepository
import com.swallow.fly.http.crypto.CryptoProvider
import com.swallow.fly.http.crypto.NoOpCryptoProvider
import com.swallow.fly.http.di.BindModel
import com.swallow.fly.http.manager.IRepositoryManager
import com.swallow.fly.http.manager.RepositoryManager
import dagger.Binds
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Wave 1（gyps 3.0.0-alpha03）架构契约测试：
 * - CryptoProvider 策略默认值/透传；
 * - BaseRepository 构造器注入 + @Binds 绑定存在（ABI 旧路径仍保留）；
 * - swallow build.gradle 的 api → implementation 收敛（只保留必要 api）。
 */
class Wave1ArchitectureContractTest {

    @Test
    fun `NoOpCryptoProvider 明文透传且算法标识不含密钥`() {
        val plain = "hello-明文".toByteArray()
        assertEquals("none", NoOpCryptoProvider.algorithm)
        assertSame(plain, NoOpCryptoProvider.encrypt(plain))
        assertSame(plain, NoOpCryptoProvider.decrypt(plain))
    }

    @Test
    fun `自定义 CryptoProvider 通过 FoundationConfig 注入`() {
        val provider = object : CryptoProvider {
            override val algorithm: String = "test-xor"
            override fun encrypt(plain: ByteArray): ByteArray = plain.map { (it.toInt() xor 1).toByte() }.toByteArray()
            override fun decrypt(cipher: ByteArray): ByteArray = encrypt(cipher)
        }
        val cfg = FoundationConfig.builder()
            .baseurl("https://example.invalid/")
            .cryptoProvider(provider)
            .build()
        assertSame(provider, cfg.cryptoProvider)
        val enc = cfg.cryptoProvider.encrypt("AB".toByteArray())
        assertArrayEquals("@C".toByteArray(), enc)
        assertArrayEquals("AB".toByteArray(), cfg.cryptoProvider.decrypt(enc))
    }

    @Test
    fun `BaseRepository 新增构造器注入且保留 ABI 字段`() {
        val ctor = BaseRepository::class.java.getDeclaredConstructor(RepositoryManager::class.java)
        assertNotNull("必须提供 protected constructor(RepositoryManager)", ctor)
        assertNotNull("无参构造必须保留（alpha02 兼容）", BaseRepository::class.java.getDeclaredConstructor())
        assertNotNull("字段注入点 repositoryManager 必须保留（ABI 契约）",
            BaseRepository::class.java.getDeclaredField("repositoryManager"))
    }

    @Test
    fun `BindModel 用 Binds 绑定 IRepositoryManager`() {
        val method = BindModel::class.java.declaredMethods.firstOrNull { it.name == "bindRepositoryManager" }
        assertNotNull("BindModel.bindRepositoryManager 必须存在", method)
        assertEquals(IRepositoryManager::class.java, method!!.returnType)
        assertEquals(RepositoryManager::class.java, method.parameterTypes[0])
        assertTrue("必须标注 @Binds", method.isAnnotationPresent(Binds::class.java))
    }

    @Test
    fun `swallow 依赖 api 收敛为必要集合 其余走 implementation`() {
        val gradle = File("build.gradle").readText()
        val apiLines = gradle.lines().filter { it.trimStart().startsWith("api ") || it.trimStart().startsWith("api(") }
        assertTrue("api 数量应从重构前的 38 处收敛（含 fileTree），实际=${apiLines.size}", apiLines.size <= 32)

        val shouldBeImplementation = listOf(
            "libs.androidx.paging.runtime.ktx",
            "libs.navigation.fragment.ktx",
            "libs.navigation.ui.ktx",
            "libs.androidx.viewpager2",
            "libs.androidx.legacy.support.v4",
            "libs.androidx.hilt.navigation.fragment",
            "libs.immersionbar",
            "libs.glide.okhttp3.integration"
        )
        shouldBeImplementation.forEach { dep ->
            assertTrue("$dep 必须是 implementation", gradle.contains("implementation $dep"))
            assertTrue(
                "$dep 不得再出现在 api 行",
                gradle.lines().none { line ->
                    val t = line.trimStart()
                    (t.startsWith("api $dep")) || (t.startsWith("api($dep"))
                }
            )
        }
        // 下游兼容必需的 api 仍在
        listOf(
            "api libs.material",
            "api libs.androidx.fragment.ktx",
            "api libs.kotlinx.coroutines.core",
            "api libs.eventbus",
            "api libs.room.runtime",
            "api libs.retrofit.core",
            "api libs.therouter.router",
            "api libs.utilcodex"
        ).forEach { required ->
            assertTrue("兼容必需项缺失: $required", gradle.contains(required) || gradle.contains(required.replace("api libs.utilcodex", "api(libs.utilcodex)")))
        }
    }
}
