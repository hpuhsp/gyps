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
import org.junit.Assert.assertFalse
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
    fun `3_0_0-alpha08 双独立坐标依赖边界：dream-whale 干净且核心库归还`() {
        val gradle = File("build.gradle").readText()
        val legacy = File("../foundation-legacy-compat/build.gradle").readText()

        // swallow 彻底剥离 legacy-compat
        assertTrue("swallow 不应再 api project(':foundation-legacy-compat')",
            !gradle.contains("api project(':foundation-legacy-compat')"))
        assertTrue("swallow 应保留 api project(':foundation-contracts')",
            gradle.contains("api project(':foundation-contracts')"))

        // 核心能力库归还 swallow，且以 api 暴露保证下游零改动
        listOf(
            "libs.timber", "libs.mmkv.static", "libs.room.runtime", "libs.room.ktx",
            "libs.glide.core", "libs.retrofit.core", "libs.retrofit.converter.gson",
            "libs.retrofit.url.manager", "libs.therouter.router",
            "libs.lifecycle.viewmodel.savedstate", "libs.kotlinx.coroutines.android"
        ).forEach { dep ->
            assertTrue("swallow 必须归还核心库 api $dep", gradle.contains("api $dep"))
        }
        // 真·老库不再出现在 swallow
        listOf(
            "libs.eventbus", "libs.easypermissions", "libs.utilcodex",
            "libs.androidx.multidex", "libs.lifecycle.common.java8", "libs.immersionbar"
        ).forEach { legacyDep ->
            assertFalse("$legacyDep 不得再出现在 swallow 依赖中", gradle.contains(legacyDep))
        }
        assertFalse("swallow 不得再含 legacy-support-v4", gradle.contains("libs.androidx.legacy.support.v4"))
        assertFalse("swallow 不得再 useLibrary org.apache.http.legacy", gradle.contains("org.apache.http.legacy"))

        // legacy-compat 内部 compileOnly swallow，仅保留 6 项老依赖
        assertTrue("legacy 必须 compileOnly project(':swallow')", legacy.contains("compileOnly project(':swallow')"))
        assertTrue("legacy 必须 testImplementation project(':swallow')", legacy.contains("testImplementation project(':swallow')"))
        listOf(
            "libs.eventbus", "libs.easypermissions", "libs.utilcodex",
            "libs.androidx.multidex", "libs.lifecycle.common.java8", "libs.immersionbar"
        ).forEach { dep -> assertTrue("legacy 必须保留 api $dep", legacy.contains("api $dep")) }
        listOf(
            "libs.timber", "libs.mmkv.static", "libs.room.runtime", "libs.glide.core",
            "libs.retrofit.core", "libs.retrofit.url.manager", "libs.therouter.router",
            "libs.kotlinx.coroutines.android"
        ).forEach { coreDep -> assertFalse("legacy 不应再 api $coreDep", legacy.contains("api $coreDep")) }

        // 核心 UI/生命周期契约仍在 swallow api
        listOf(
            "api libs.material", "api libs.androidx.fragment.ktx", "api libs.androidx.appcompat",
            "api libs.hilt.android", "api libs.lifecycle.runtime.ktx"
        ).forEach { required -> assertTrue("核心 api 缺失: $required", gradle.contains(required)) }
    }

}
