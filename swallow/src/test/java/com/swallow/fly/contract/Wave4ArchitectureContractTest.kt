package com.swallow.fly.contract

import androidx.lifecycle.SavedStateHandle
import com.swallow.fly.base.app.config.FoundationConfig
import com.swallow.fly.base.app.config.FoundationConfigBootstrap
import com.swallow.fly.base.app.config.FoundationConfigContributor
import com.swallow.fly.base.app.config.FoundationConfigHiltEntryPoint
import com.swallow.fly.base.app.config.FoundationConfigHiltModule
import com.swallow.fly.base.viewmodel.BaseUiStateViewModel
import com.swallow.fly.base.viewmodel.PagingUiState
import com.swallow.fly.http.RetryPolicy
import com.swallow.fly.http.crypto.CRYPTO_PROTOCOL_V1
import com.swallow.fly.http.crypto.VersionNegotiatingCryptoProvider
import com.swallow.fly.storage.FoundationConfig as LegacyStorageFoundationConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Wave 4（gyps 3.0.0-alpha04）架构契约测试：
 * 1) `:foundation-contracts` 纯 Kotlin/JVM 模块存在且源码无 Android 依赖（同包名重导出）；
 * 2) 双 FoundationConfig 去歧义：storage 版本 @Deprecated 且委托 canonical；库 manifest 不自动注册；
 * 3) api 收窄 + legacy-compat 桥 + consumer-rules + 新依赖清单；
 * 4) 网络/重试/加密/UDF 的 Additive 扩展均可编译调用；
 * 5) 声明式配置入口（Hilt EntryPoint + App Startup Initializer）与 BOM/发布脚本同步。
 */
class Wave4ArchitectureContractTest {

    @Test
    fun `contracts 模块存在且纯 Kotlin 源文件已迁入`() {
        val moduleBuild = File("../foundation-contracts/build.gradle").readText()
        assertTrue(moduleBuild.contains("java-library"))
        assertTrue(moduleBuild.contains("kotlin.jvm"))
        assertTrue(moduleBuild.contains("artifactId = 'foundation-contracts'"))
        listOf(
            "http/result/HttpResult.kt",
            "http/result/BaseResponse.kt",
            "http/error/HttpError.kt",
            "http/error/ErrorDisplayStrategy.kt",
            "http/crypto/CryptoProvider.kt",
            "http/RetryPolicy.kt",
            "storage/KVStore.kt",
            "storage/AsyncKeyValueStore.kt",
            "storage/StorageNamespace.kt",
            "base/viewmodel/PagingUiState.kt"
        ).forEach { rel ->
            val f = File("../foundation-contracts/src/main/kotlin/com/swallow/fly/$rel")
            assertTrue("contracts 缺少 $rel", f.isFile)
        }
        // 原位置不得残留重复类
        assertTrue("swallow 不应再保留 HttpResult.kt（已迁入 contracts）",
            !File("src/main/java/com/swallow/fly/http/result/HttpResult.kt").exists())
        assertTrue("swallow 不应再保留 KVStore.kt（已迁入 contracts）",
            !File("src/main/java/com/swallow/fly/storage/KVStore.kt").exists())
    }

    @Test
    fun `storage FoundationConfig 已 Deprecated 并委托 canonical 含 kvBackend`() {
        val legacySrc = File("src/main/java/com/swallow/fly/storage/FoundationConfig.kt").readText()
        assertTrue("legacy 对象必须标注 @Deprecated", legacySrc.contains("@Deprecated"))
        assertTrue("legacy 必须委托到 base.app.config.FoundationConfig",
            legacySrc.contains("com.swallow.fly.base.app.config.FoundationConfig.kvBackend"))
        val canonicalSrc = File("src/main/java/com/swallow/fly/base/app/config/FoundationConfig.kt").readText()
        assertTrue("canonical 必须包含 KvBackend 枚举", canonicalSrc.contains("enum class KvBackend"))
        assertTrue("canonical 必须持有 kvBackend 状态", canonicalSrc.contains("var kvBackend: KvBackend"))
        assertTrue("canonical 必须持有 migrateFromSp 状态", canonicalSrc.contains("var migrateFromSp: Boolean"))

        // 运行时委托：legacy setter -> canonical getter，反向一致
        @Suppress("DEPRECATION")
        run {
            FoundationConfig.kvBackend = FoundationConfig.KvBackend.LEGACY_SP_ONLY
            assertEquals(FoundationConfig.KvBackend.LEGACY_SP_ONLY, FoundationConfig.kvBackend)
            assertEquals(LegacyStorageFoundationConfig.KvBackend.LEGACY_SP_ONLY, LegacyStorageFoundationConfig.kvBackend)
            LegacyStorageFoundationConfig.kvBackend = LegacyStorageFoundationConfig.KvBackend.MMKV_DUAL_WRITE
            assertEquals(FoundationConfig.KvBackend.MMKV_DUAL_WRITE, FoundationConfig.kvBackend)

            FoundationConfig.migrateFromSp = false
            assertTrue(!LegacyStorageFoundationConfig.migrateFromSp)
            LegacyStorageFoundationConfig.migrateFromSp = true
            assertTrue(FoundationConfig.migrateFromSp)
            FoundationConfig.resetForTest()
        }
    }

    @Test
    fun `swallow manifest 不再自动注册 GlobalConfiguration 且无 api github 兜底`() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertTrue("manifest 不得再注册 GlobalConfiguration ConfigModule",
            !manifest.contains("com.swallow.fly.base.app.config.GlobalConfiguration"))
        assertTrue("manifest 必须声明 App Startup 声明式入口 InitializationProvider",
            manifest.contains("androidx.startup.InitializationProvider"))
        assertTrue("manifest 必须挂 FoundationAppStartupInitializer meta-data",
            manifest.contains("FoundationAppStartupInitializer"))
        val mainDir = File("src/main")
        mainDir.walkTopDown().filter { it.isFile && (it.extension == "kt" || it.extension == "java" || it.name.endsWith(".xml")) }
            .forEach { f ->
                assertTrue("${f.name} 仍含 api.github.com", !f.readText().contains("api.github.com"))
            }
    }

    @Test
    fun `声明式配置入口 Hilt 与 App Startup 类与方法存在`() {
        assertTrue(FoundationConfigHiltEntryPoint::class.java.isInterface)
        assertNotNull(FoundationConfigHiltEntryPoint::class.java.getMethod("foundationConfigContributors"))
        assertNotNull(FoundationConfigContributor::class.java.getMethod("configure", android.content.Context::class.java, FoundationConfig.Builder::class.java))
        assertNotNull(FoundationConfigBootstrap::class.java.getMethod("installFromHilt", android.app.Application::class.java))
        assertNotNull(FoundationConfigBootstrap::class.java.getMethod("installFromContributors", android.content.Context::class.java, java.util.Collection::class.java))
        assertNotNull(FoundationConfigBootstrap::class.java.getMethod("readManifestBaseUrl", android.content.Context::class.java))
        assertNotNull(File("src/main/java/com/swallow/fly/base/app/config/FoundationAppStartupInitializer.kt").readText().let {
            assertTrue(it.contains("Initializer<Unit>"))
            true
        })
        assertTrue("Hilt 多绑定模块必须存在", FoundationConfigHiltModule::class.java.simpleName.isNotEmpty())
        assertNotNull(com.swallow.fly.base.app.config.NoOpFoundationConfigContributor)
    }

    @Test
    fun `网络超时与加密协商与 UDF 扩展为 Additive`() {
        val cfg = FoundationConfig.builder()
            .baseurl("https://example.invalid/")
            .connectTimeoutMs(15_000L)
            .readTimeoutMs(20_000L)
            .writeTimeoutMs(25_000L)
            .callTimeoutMs(35_000L)
            .build()
        assertEquals(15_000L, cfg.connectTimeoutMs)
        assertEquals(20_000L, cfg.readTimeoutMs)
        assertEquals(25_000L, cfg.writeTimeoutMs)
        assertEquals(35_000L, cfg.callTimeoutMs)
        assertEquals(10_000L, FoundationConfig.DEFAULT_CONNECT_TIMEOUT_MS)
        assertEquals(30_000L, FoundationConfig.DEFAULT_CALL_TIMEOUT_MS)

        val clientSrc = File("src/main/java/com/swallow/fly/http/di/ClientModule.kt").readText()
        assertTrue(clientSrc.contains("writeTimeout("))
        assertTrue(clientSrc.contains("callTimeout("))
        assertTrue(clientSrc.contains("FoundationConfig.currentOrNull()"))

        val adapterSrc = File("src/main/java/com/swallow/fly/http/CoroutineCallAdapterFactory.kt").readText()
        assertTrue("CoroutineCallAdapterFactory 必须 @Deprecated 且保留类", adapterSrc.contains("@Deprecated"))

        val provider = object : VersionNegotiatingCryptoProvider {
            override val algorithm: String = "v1-test"
            override fun encrypt(plain: ByteArray): ByteArray = plain
            override fun decrypt(cipher: ByteArray): ByteArray = cipher
        }
        assertEquals(CRYPTO_PROTOCOL_V1, provider.protocolVersion)
        assertEquals(setOf(CRYPTO_PROTOCOL_V1), provider.supportedVersions())

        val retrySrc = File("../foundation-contracts/src/main/kotlin/com/swallow/fly/http/RetryPolicy.kt").readText()
        assertTrue("RetryPolicy 必须支持指数退避", retrySrc.contains("initialDelayMillis") && retrySrc.contains("backoffFactor"))
        assertTrue(RetryPolicy.exponential().initialDelayMillis > 0L)

        val repo = BaseRepositoryProbe()
        val flow = repo.safeApiWithPolicy(RetryPolicy.Idempotent(maxRetries = 1L))
        assertNotNull(flow)

        // SavedStateHandle 构造重载 + PagingUiState 模板
        val handle = SavedStateHandle()
        val vm = SavedStateProbe(handle)
        vm.put("k", "v")
        assertEquals("v", vm.read("k"))
        val paging = PagingUiState(listOf("a")).append(listOf("b"), endReached = true)
        assertEquals(listOf("a", "b"), paging.items)
        assertTrue(paging.endReached)
    }

    @Test
    fun `发布与 BOM 同步四件套`() {
        val bom = File("../foundation-bom/build.gradle").readText()
        assertTrue(bom.contains("io.github.hpuhsp:dream-whale:3.0.0-alpha05"))
        assertTrue(bom.contains("io.github.hpuhsp:foundation-contracts:3.0.0-alpha05"))
        assertTrue(bom.contains("io.github.hpuhsp:foundation-legacy-compat:3.0.0-alpha05"))
        assertTrue(bom.contains("com.walle.mobile:base:3.0.0-alpha03"))
        val root = File("../build.gradle").readText()
        assertTrue(root.contains("foundation-contracts/\${version}"))
        assertTrue(root.contains("foundation-legacy-compat/\${version}"))
        val script = File("../scripts/publish-central-bundle.ps1").readText()
        assertTrue(script.contains(":foundation-contracts:publishAllPublicationsToLocalStagingRepository"))
        assertTrue(script.contains(":foundation-legacy-compat:publishAllPublicationsToLocalStagingRepository"))
        val props = File("../gradle.properties").readText()
        assertTrue(props.contains("VERSION_NAME=3.0.0-alpha05"))
        val rules = File("consumer-rules.pro").readText()
        assertTrue(rules.contains("com.swallow.fly.base.app.ConfigModule"))
        assertTrue(rules.contains("com.swallow.fly.http.result.**"))
        assertTrue(rules.contains("com.swallow.fly.base.app.config.FoundationConfig"))
    }

    // ---- probe 子类（不依赖 Hilt/Robolectric） ----

    private class BaseRepositoryProbe : com.swallow.fly.base.repository.BaseRepository() {
        fun safeApiWithPolicy(policy: RetryPolicy) =
            safeApiFlow(policy) { "ok" }
    }

    private class SavedStateProbe(handle: SavedStateHandle) :
        BaseUiStateViewModel<Int, String>(handle) {
        override fun initialState(): Int = 0
        fun put(key: String, value: String) = putSavedState(key, value)
        @Suppress("UNCHECKED_CAST")
        fun read(key: String): String = savedState(key, "")
    }
}
