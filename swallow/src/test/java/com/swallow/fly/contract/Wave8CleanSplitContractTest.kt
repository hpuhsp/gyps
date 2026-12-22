package com.swallow.fly.contract

import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityOptionsCompat
import com.swallow.fly.ext.permission.PermissionRequester
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Wave 8（gyps 3.0.0-alpha08）双独立坐标契约测试：
 * 1) dream-whale POM 不含 foundation-legacy-compat/eventbus/easypermissions/utilcodex/immersionbar/multidex；
 * 2) swallow Manifest 不含 5 项敏感权限（迁入 legacy-compat）；
 * 3) dream-whale 与 foundation-legacy-compat 0 重复类；
 * 4) EdgeToEdgeExt 现代沉浸式能力与 PermissionRequester 取消/注销清理语义正常。
 */
class Wave8CleanSplitContractTest {

    private fun read(rel: String): String = File(rel).readText()

    @Test
    fun `dream-whale POM 不含 legacy-compat 与老库依赖`() {
        val pom = File("build/publications/release/pom-default.xml")
        assertTrue("未生成 dream-whale POM：${pom.absolutePath}", pom.isFile)
        val text = pom.readText()
        assertTrue("POM 必须是 dream-whale", text.contains("<artifactId>dream-whale</artifactId>"))
        listOf(
            "foundation-legacy-compat", "eventbus", "easypermissions",
            "utilcodex", "immersionbar", "multidex"
        ).forEach { forbidden ->
            assertFalse(
                "dream-whale POM 不得包含依赖/标记：$forbidden",
                text.contains(forbidden, ignoreCase = true)
            )
        }
        // 新项目应有的核心库仍在 POM
        listOf("retrofit", "room-runtime", "mmkv-static", "timber").forEach { core ->
            assertTrue("dream-whale POM 缺少核心库：$core", text.contains(core, ignoreCase = true))
        }
    }

    @Test
    fun `swallow Manifest 不含 5 项敏感权限且 legacy-compat 承接`() {
        val manifest = read("src/main/AndroidManifest.xml")
        listOf(
            "android.permission.WRITE_EXTERNAL_STORAGE",
            "android.permission.READ_EXTERNAL_STORAGE",
            "android.permission.ACCESS_WIFI_STATE",
            "android.permission.CHANGE_WIFI_STATE",
            "android.permission.READ_PHONE_STATE"
        ).forEach { permission ->
            assertFalse("swallow Manifest 不得含 $permission", manifest.contains(permission))
        }
        assertTrue(manifest.contains("android.permission.INTERNET"))
        assertTrue(manifest.contains("android.permission.ACCESS_NETWORK_STATE"))
        assertTrue(manifest.contains("FoundationAppStartupInitializer"))

        val legacyManifest = File("../foundation-legacy-compat/src/main/AndroidManifest.xml").readText()
        listOf(
            "android.permission.WRITE_EXTERNAL_STORAGE",
            "android.permission.READ_EXTERNAL_STORAGE",
            "android.permission.ACCESS_WIFI_STATE",
            "android.permission.CHANGE_WIFI_STATE",
            "android.permission.READ_PHONE_STATE"
        ).forEach { permission ->
            assertTrue("legacy-compat Manifest 必须承接 $permission", legacyManifest.contains(permission))
        }
    }

    @Test
    fun `dream-whale 与 foundation-legacy-compat 0 重复类且外迁类保包名`() {
        val swallowMain = File("src/main/java")
        val legacyMain = File("../foundation-legacy-compat/src/main/java")
        fun relativeSources(dir: File): Set<String> =
            dir.walkTopDown().filter { it.isFile && it.extension in setOf("kt", "java") }
                .map { it.relativeTo(dir).invariantSeparatorsPath }
                .toSet()

        val swallowSources = relativeSources(swallowMain)
        val legacySources = relativeSources(legacyMain)
        val duplicates = swallowSources.intersect(legacySources)
        assertTrue("dream-whale 与 legacy-compat 存在重复源码类：$duplicates", duplicates.isEmpty())

        // 外迁类 100% 保留原包名/原路径（legacy 有、swallow 无）
        val moved = listOf(
            "com/swallow/fly/base/view/BaseActivity.kt",
            "com/swallow/fly/base/view/BaseFragment.kt",
            "com/swallow/fly/base/view/BaseLazyFragment.kt",
            "com/swallow/fly/base/view/FastBaseActivity.kt",
            "com/swallow/fly/base/viewmodel/BaseViewModel.kt",
            "com/swallow/fly/base/viewmodel/NonStickyLiveData.kt",
            "com/swallow/fly/base/event/BaseStateEvent.kt",
            "com/swallow/fly/base/IActivity.kt",
            "com/swallow/fly/base/IFragment.kt",
            "com/swallow/fly/base/ViewBehavior.kt",
            "com/swallow/fly/widget/CustomProgressDialog.kt",
            "com/swallow/fly/http/SSLSocketClient.java",
            "com/swallow/fly/storage/FoundationConfig.kt",
            "com/swallow/fly/base/app/config/GlobalConfiguration.kt"
        )
        moved.forEach { rel ->
            assertFalse("swallow 不应再保留 $rel", swallowSources.contains(rel))
            assertTrue("legacy-compat 必须承接 $rel（保包名）", legacySources.contains(rel))
        }
        // BaseApplication 不再继承 MultiDexApplication
        val baseApp = read("src/main/java/com/swallow/fly/base/BaseApplication.kt")
        assertTrue(baseApp.contains("class BaseApplication : Application()"))
        assertFalse(baseApp.contains("MultiDexApplication"))
    }

    @Test
    fun `EdgeToEdgeExt 基于 enableEdgeToEdge 与 WindowInsetsControllerCompat`() {
        val ext = read("src/main/java/com/swallow/fly/ext/EdgeToEdgeExt.kt")
        assertTrue(ext.contains("enableEdgeToEdge"))
        assertTrue(ext.contains("WindowInsetsControllerCompat"))
        assertTrue(ext.contains("isAppearanceLightStatusBars"))
        assertTrue(ext.contains("isAppearanceLightNavigationBars"))
        val method = Class.forName("com.swallow.fly.ext.EdgeToEdgeExtKt").declaredMethods
            .firstOrNull { it.name == "enableEdgeToEdgeCompat" }
        assertTrue("应暴露 ComponentActivity.enableEdgeToEdgeCompat", method != null)
    }

    private class FakeActivityResultLauncher : ActivityResultLauncher<Array<String>>() {
        val launched = ArrayList<Array<String>>()
        var unregistered = false

        override fun launch(input: Array<String>, options: ActivityOptionsCompat?) {
            launched.add(input.copyOf())
        }

        override fun unregister() {
            unregistered = true
        }

        override fun getContract(): ActivityResultContract<Array<String>, *> =
            ActivityResultContracts.RequestMultiplePermissions()
    }

    @Test
    fun `PermissionRequester 取消清理排队项且 unregister 清理进行中请求`() = runBlocking {
        val launcher = FakeActivityResultLauncher()
        val requester = PermissionRequester(
            launcher = launcher,
            shouldShowRationale = { true },
            mainExecutor = { action -> action.run() }
        )

        // 1) 请求 A 进行中，请求 B 排队；取消 B 后 B 不应被启动，也不阻塞队列
        val jobA = async(start = CoroutineStart.UNDISPATCHED) { requester.request(arrayOf("A")) }
        assertEquals(1, launcher.launched.size)
        val jobB = async(start = CoroutineStart.UNDISPATCHED) { requester.request(arrayOf("B")) }
        assertEquals("排队中的 B 不应立即 launch", 1, launcher.launched.size)
        jobB.cancelAndJoin()
        requester.onPermissionResult(mapOf("A" to true))
        val resultA = jobA.await()
        assertTrue(resultA.allGranted)
        assertEquals(listOf("A"), resultA.granted)
        assertEquals("已取消的排队 B 不应被启动", 1, launcher.launched.size)

        // 2) active 请求 C 被取消：结果到达应被忽略并继续队列 D
        val jobC = async(start = CoroutineStart.UNDISPATCHED) { requester.request(arrayOf("C")) }
        val jobD = async(start = CoroutineStart.UNDISPATCHED) { requester.request(arrayOf("D")) }
        assertEquals(2, launcher.launched.size)
        jobC.cancelAndJoin()
        requester.onPermissionResult(mapOf("C" to true))
        assertEquals("C 结果被忽略后应启动 D", 3, launcher.launched.size)
        assertEquals("D", launcher.launched[2][0])
        requester.onPermissionResult(mapOf("D" to true))
        assertTrue(jobD.await().allGranted)

        // 3) unregister 清理 active(E) + queued(F)，且取消挂起调用避免泄漏
        val jobE = async(start = CoroutineStart.UNDISPATCHED) { requester.request(arrayOf("E")) }
        val jobF = async(start = CoroutineStart.UNDISPATCHED) { requester.request(arrayOf("F")) }
        assertEquals(4, launcher.launched.size)
        requester.unregister()
        assertTrue("unregister 必须调用 launcher.unregister()", launcher.unregistered)
        yield()
        assertTrue("active E 挂起请求应被取消", jobE.isCancelled || runCatching { jobE.await() }.exceptionOrNull() is CancellationException)
        assertTrue("queued F 挂起请求应被取消", jobF.isCancelled || runCatching { jobF.await() }.exceptionOrNull() is CancellationException)
        assertEquals("unregister 后不得再启动 F", 4, launcher.launched.size)
    }
}
