package com.swallow.fly.contract

import com.swallow.fly.ext.event.AppEventBus
import com.swallow.fly.ext.permission.PermissionCompat
import com.swallow.fly.ext.permission.PermissionResult
import com.swallow.fly.utils.DownloadFileManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.Source
import okio.Timeout
import okio.buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Wave 7（gyps 3.0.0-alpha07）增量能力契约测试：
 * - AppEventBus 强类型发送/过滤接收（runTest）
 * - PermissionCompat（PermissionResult 纯逻辑全授权/部分拒绝/永久拒绝 + 设置 Intent 构造校验）
 * - BaseActivity hideDialog 未初始化 loadingDialog 安全
 * - DownloadFileManager 写流中途 IO 异常自动清理残留半截文件
 * - BaseActivity / BaseFragment 源码零 ToastUtils 依赖
 * - 其他 Wave 7 能力/脱钩/Nit 契约（DisplayExt / AppInfoExt / ConfigModule·ManifestParser @Deprecated）
 */
class Wave7CapabilityContractTest {

    private data class Wave7TestEvent(val id: Int)
    private data class Wave7OtherEvent(val id: Int)

    private fun source(path: String): String = File(path).readText()

    private fun codeOnly(src: String): String = src.lines()
        .filterNot { line ->
            val t = line.trimStart()
            t.startsWith("//") || t.startsWith("*") || t.startsWith("/*")
        }
        .joinToString("\n")

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `AppEventBus 强类型发送与过滤接收 post 与 emit`() = runTest {
        val received = mutableListOf<Wave7TestEvent>()
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            AppEventBus.flowOf<Wave7TestEvent>().collect { received.add(it) }
        }
        AppEventBus.post(Wave7OtherEvent(1))
        AppEventBus.post(Wave7TestEvent(2))
        AppEventBus.emit(Wave7TestEvent(3))
        AppEventBus.post(Wave7OtherEvent(4))
        AppEventBus.post(Wave7TestEvent(5))
        runCurrent()
        assertEquals(
            listOf(Wave7TestEvent(2), Wave7TestEvent(3), Wave7TestEvent(5)),
            received
        )
        job.cancel()
    }

    @Test
    fun `AppEventBus 源码契约 SharedFlow 64 容量 类型过滤 与 repeatOnLifecycle`() {
        val src = source("src/main/java/com/swallow/fly/ext/event/AppEventBus.kt")
        assertTrue(src.contains("MutableSharedFlow<Any>"))
        assertTrue(src.contains("extraBufferCapacity = 64"))
        assertTrue(src.contains("filterIsInstance"))
        assertTrue(src.contains("repeatOnLifecycle"))
        assertTrue(src.contains("Lifecycle.State.STARTED"))
        assertTrue(src.contains("BaseUiStateViewModel") && src.contains("Channel"))
        assertTrue(src.contains("suspend fun emit(event: Any)"))
        assertTrue(src.contains("fun post(event: Any)"))
    }

    @Test
    fun `PermissionResult 全授权 分支`() {
        val requested = arrayOf("A", "B", "C", "A")
        val result = PermissionResult.from(
            requested = requested,
            grants = mapOf("A" to true, "B" to true, "C" to true),
            shouldShowRationale = { true }
        )
        assertTrue(result.allGranted)
        assertEquals(listOf("A", "B", "C"), result.granted)
        assertTrue(result.denied.isEmpty())
        assertTrue(result.permanentlyDenied.isEmpty())
    }

    @Test
    fun `PermissionResult 部分拒绝 与 永久拒绝 判定分支`() {
        val requested = arrayOf("READ", "WRITE", "CAMERA", "LOCATION")
        val result = PermissionResult.from(
            requested = requested,
            grants = mapOf("READ" to true, "WRITE" to false, "CAMERA" to false, "LOCATION" to false),
            shouldShowRationale = { permission -> permission == "WRITE" }
        )
        assertFalse(result.allGranted)
        assertEquals(listOf("READ"), result.granted)
        assertEquals(listOf("WRITE"), result.denied)
        assertEquals(listOf("CAMERA", "LOCATION"), result.permanentlyDenied)

        // 混合：部分拒绝（可再次申请）
        val partial = PermissionResult.from(
            requested = requested,
            grants = mapOf("READ" to true, "WRITE" to false, "CAMERA" to true, "LOCATION" to true),
            shouldShowRationale = { true }
        )
        assertFalse(partial.allGranted)
        assertEquals(listOf("WRITE"), partial.denied)
        assertTrue(partial.permanentlyDenied.isEmpty())

        // 默认 rationale 全 true：未授权均进入 denied
        val defaultRationale = PermissionResult.from(
            requested = arrayOf("X"),
            grants = mapOf("X" to false)
        )
        assertFalse(defaultRationale.allGranted)
        assertEquals(listOf("X"), defaultRationale.denied)
        assertTrue(defaultRationale.permanentlyDenied.isEmpty())
    }

    @Test
    fun `PermissionCompat 设置 Intent 构造校验`() {
        assertEquals("package:com.example.app", PermissionCompat.appSettingsUri("com.example.app"))
        val src = source("src/main/java/com/swallow/fly/ext/permission/PermissionCompat.kt")
        assertTrue("必须使用系统应用详情设置 Action", src.contains("Settings.ACTION_APPLICATION_DETAILS_SETTINGS"))
        assertTrue("必须使用 package uri 定位当前应用", src.contains("Uri.parse(appSettingsUri(context.packageName))"))
        assertTrue("必须携带 FLAG_ACTIVITY_NEW_TASK", src.contains("Intent.FLAG_ACTIVITY_NEW_TASK"))
        assertTrue("openAppSettings 需捕获 ActivityNotFoundException 返回 false", src.contains("ActivityNotFoundException"))
        assertTrue("启动器基于 RequestMultiplePermissions", src.contains("ActivityResultContracts.RequestMultiplePermissions()"))
        assertTrue("必须在 ComponentActivity 注册期创建", src.contains("fun ComponentActivity.rememberPermissionLauncher"))
        assertTrue("必须在 Fragment 注册期创建", src.contains("fun Fragment.rememberPermissionLauncher"))
        assertTrue("必须提供 suspend request", src.contains("suspend fun request(permissions: Array<String>): PermissionResult"))
        assertTrue("必须提供回调版 launch", src.contains("fun launch(permissions: Array<String>, onResult: (PermissionResult) -> Unit)"))
        assertTrue("必须提供 openAppSettings(context)", src.contains("fun openAppSettings(context: Context): Boolean"))
    }

    @Test
    fun `BaseActivity hideDialog 在 loadingDialog 未初始化时安全不崩`() {
        val src = codeOnly(source("src/main/java/com/swallow/fly/base/view/BaseActivity.kt"))
        val match = Regex("""open fun hideDialog\(\)\s*\{([^}]*)\}""").find(src)
        assertNotNull("应存在 open fun hideDialog()", match)
        val body = match!!.groupValues[1]
        assertTrue("hideDialog 必须调用 dismissLoadingDialogSafely()", body.contains("dismissLoadingDialogSafely()"))
        assertFalse("hideDialog 不得直接调用 loadingDialog.dismiss()", body.contains("loadingDialog.dismiss()"))
        assertTrue("dismissLoadingDialogSafely 必须检查 ::loadingDialog.isInitialized",
            src.contains("if (::loadingDialog.isInitialized)"))
        assertTrue("dismissLoadingDialogSafely 方法应存在",
            BaseActivityClass.declaredMethods.any { it.name == "dismissLoadingDialogSafely" })
    }

    private companion object {
        val BaseActivityClass = Class.forName("com.swallow.fly.base.view.BaseActivity")
    }

    @Test
    fun `DownloadFileManager 写流中途 IO 异常自动清理残留半截文件`() {
        val target = File(System.getProperty("java.io.tmpdir"), "wave7-partial-${System.nanoTime()}.bin")
        target.delete()
        try {
            val partialBytes = ByteArray(2048) { 7 }
            val body = object : ResponseBody() {
                override fun contentType(): MediaType? = "application/octet-stream".toMediaType()
                override fun contentLength(): Long = -1L
                override fun source(): BufferedSource {
                    var firstRead = true
                    val source = object : Source {
                        override fun read(sink: Buffer, byteCount: Long): Long {
                            if (firstRead) {
                                firstRead = false
                                sink.write(partialBytes, 0, partialBytes.size)
                                return partialBytes.size.toLong()
                            }
                            throw IOException("simulated mid-stream failure")
                        }

                        override fun timeout(): Timeout = Timeout.NONE
                        override fun close() = Unit
                    }
                    return source.buffer()
                }
            }
            val client = OkHttpClient.Builder().addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body)
                    .build()
            }.build()

            val latch = CountDownLatch(1)
            val failures = AtomicInteger(0)
            val successes = AtomicInteger(0)
            val callback = object : DownloadFileManager.StateCallBack {
                override fun downloadFailure() {
                    failures.incrementAndGet()
                    latch.countDown()
                }

                override fun downloadSuccess(file: File) {
                    successes.incrementAndGet()
                    latch.countDown()
                }
            }
            DownloadFileManager.download(client, "https://example.invalid/partial", target, callback)
            assertTrue("写流 IO 异常必须回调 onFail（5s 内）", latch.await(5, TimeUnit.SECONDS))
            assertEquals(1, failures.get())
            assertEquals(0, successes.get())
            assertFalse("写流中断产生的半截 saveFile 必须被清理", target.exists())

            val src = codeOnly(source("src/main/java/com/swallow/fly/utils/DownloadFileManager.kt"))
            assertTrue("必须包含半截文件清理逻辑", src.contains("cleanupPartialFile"))
            assertTrue("清理需使用 runCatching", src.contains("runCatching") && src.contains("saveFile.delete()"))
        } finally {
            target.delete()
        }
    }

    @Test
    fun `BaseActivity 与 BaseFragment 源码零 ToastUtils 依赖并切换 ToastExt`() {
        val activity = source("src/main/java/com/swallow/fly/base/view/BaseActivity.kt")
        val fragment = source("src/main/java/com/swallow/fly/base/view/BaseFragment.kt")
        assertFalse("BaseActivity 不得引用 ToastUtils", activity.contains("ToastUtils"))
        assertFalse("BaseActivity 不得引用 com.blankj.utilcode", activity.contains("com.blankj.utilcode"))
        assertTrue("BaseActivity 应使用 gyps toastOnMain", activity.contains("toastOnMain"))
        assertFalse("BaseFragment 不得引用 ToastUtils", fragment.contains("ToastUtils"))
        assertFalse("BaseFragment 不得引用 com.blankj.utilcode", fragment.contains("com.blankj.utilcode"))
        assertTrue("BaseFragment 应使用 gyps toastOnMain", fragment.contains("toastOnMain"))
        val toastExt = source("src/main/java/com/swallow/fly/ext/ToastExt.kt")
        assertTrue("ToastExt 需提供主线程安全 toastOnMain", toastExt.contains("fun Context.toastOnMain"))
        assertTrue("toastOnMain 需切主线程", toastExt.contains("Looper.getMainLooper()"))
    }

    @Test
    fun `Wave7 扩展与 Nit 收尾源码契约`() {
        val display = source("src/main/java/com/swallow/fly/ext/DisplayExt.kt")
        listOf("fun Context.dp2px", "fun Context.sp2px", "fun Context.px2dp", "val Context.screenWidth", "val Context.screenHeight").forEach {
            assertTrue("DisplayExt 缺少：$it", display.contains(it))
        }
        val appInfo = source("src/main/java/com/swallow/fly/ext/AppInfoExt.kt")
        listOf("val Context.appVersionName", "val Context.appVersionCode", "val Context.isAppDebug").forEach {
            assertTrue("AppInfoExt 缺少：$it", appInfo.contains(it))
        }
        val configModule = source("src/main/java/com/swallow/fly/base/app/ConfigModule.kt")
        assertTrue(configModule.contains("@Deprecated("))
        assertTrue(configModule.contains("FoundationConfigContributor (@IntoSet) + App Startup"))
        assertTrue(configModule.contains("4.0 移除"))
        assertTrue("ConfigModule 原逻辑与方法必须保留", configModule.contains("fun applyOptions") && configModule.contains("fun injectModulesLifecycle"))
        val manifest = source("src/main/java/com/swallow/fly/base/app/parse/ManifestParser.kt")
        assertTrue(manifest.contains("@Deprecated("))
        assertTrue(manifest.contains("FoundationConfigContributor (@IntoSet) + App Startup"))
        assertTrue("ManifestParser 反射逻辑必须保留", manifest.contains("Class.forName(className)"))
    }
}
