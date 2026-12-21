package com.swallow.fly.contract

import com.hsp.resource.router.ARouterManager
import com.swallow.fly.base.app.config.FoundationConfig
import com.swallow.fly.base.view.BaseActivity
import com.swallow.fly.http.SSLSocketClient
import com.swallow.fly.http.interceptor.BaseUrlParser
import com.swallow.fly.http.interceptor.RequestInterceptor
import com.swallow.fly.http.manager.RepositoryManager
import com.swallow.fly.service.DownloadService
import com.swallow.fly.storage.MmkvKVStore
import com.swallow.fly.storage.MmkvSharedPreferencesAdapter
import com.swallow.fly.utils.DownloadFileManager
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject

/**
 * Wave 6（gyps 3.0.0-alpha06）质量修复契约测试：
 * P0：DownloadService 代理创建、DownloadFileManager 错误/空响应 onFail、BaseActivity 未初始化 dialog 安全、consumer-rules 清理；
 * P1：Mmkv 异常收窄与多进程开关、RequestInterceptor 有界日志/Timber、ARouterManager 幂等、SSLSocketClient @Deprecated、
 *     RepositoryManager 显式不支持缓存、!! 清理、DateUtils ThreadLocal、GsonPrefs 共享 Gson、AppDataBaseManager 同步方法 @Deprecated。
 */
class Wave6QualityContractTest {

    @Before
    fun setUp() {
        FoundationConfig.resetForTest()
    }

    @After
    fun tearDown() {
        FoundationConfig.resetForTest()
    }

    private fun source(path: String): String = File(path).readText()

    private fun codeOnly(src: String): String = src.lines()
        .filterNot { line ->
            val t = line.trimStart()
            t.startsWith("//") || t.startsWith("*") || t.startsWith("/*")
        }
        .joinToString("\n")

    @Test
    fun `P0 DownloadService Retrofit 代理可真实创建且支持 suspend ResponseBody`() {
        val retrofit = Retrofit.Builder()
            .baseUrl("https://example.com/")
            .build()
        val service = retrofit.create(DownloadService::class.java)
        assertNotNull("Retrofit 应能创建 DownloadService 代理（不再因 suspend 返回 Call 抛异常）", service)

        assertTrue(
            "必须保留 suspend fun downloadFile(@Url): ResponseBody",
            DownloadService::class.java.declaredMethods.any { it.name == "downloadFile" && it.parameterCount == 2 }
        )
        val callMethod = DownloadService::class.java.getMethod("downloadFileCall", String::class.java)
        assertEquals(retrofit2.Call::class.java, callMethod.returnType)
    }

    private fun clientReturning(code: Int, body: ResponseBody?): OkHttpClient =
        OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message(if (code == 200) "OK" else "Server Error")
                .body(body)
                .build()
        }.build()

    @Test
    fun `P0 DownloadFileManager 非2xx状态码触发 onFail 且不挂起`() {
        val target = File(System.getProperty("java.io.tmpdir"), "wave6-dl-${System.nanoTime()}.bin")
        try {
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
            val client = clientReturning(500, "error".toResponseBody("text/plain".toMediaType()))
            DownloadFileManager.download(client, "https://example.invalid/file", target, callback)
            assertTrue("非 2xx 必须回调 onFail（5s 内）", latch.await(5, TimeUnit.SECONDS))
            assertEquals(1, failures.get())
            assertEquals(0, successes.get())
        } finally {
            target.delete()
        }
    }

    @Test
    fun `P0 DownloadFileManager 空响应体触发 onFail 且不挂起`() {
        val target = File(System.getProperty("java.io.tmpdir"), "wave6-dl-empty-${System.nanoTime()}.bin")
        try {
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
            val client = clientReturning(200, null)
            DownloadFileManager.download(client, "https://example.invalid/empty", target, callback)
            assertTrue("空响应体必须回调 onFail（5s 内）", latch.await(5, TimeUnit.SECONDS))
            assertEquals(1, failures.get())
            assertEquals(0, successes.get())
        } finally {
            target.delete()
        }
    }

    @Test
    fun `P0 DownloadFileManager 共享客户端与流关闭及异常捕获`() {
        val src = codeOnly(source("src/main/java/com/swallow/fly/utils/DownloadFileManager.kt"))
        assertTrue("必须复用共享 OkHttpClient（sharedClient）", src.contains("sharedClient"))
        assertFalse("下载方法内不得每次 new OkHttpClient()", src.contains("val mOkHttpClient = OkHttpClient()"))
        assertTrue("必须校验 response.isSuccessful", src.contains("resp.isSuccessful") || src.contains("response.isSuccessful"))
        assertTrue("body == null 必须触发 onFail", src.contains("if (body == null)"))
        assertTrue("必须对响应与输出流使用 use() 自动关闭", src.contains("response.use") && src.contains("FileOutputStream(saveFile).use"))
        assertTrue("必须捕获 IOException 并回调 onFail", src.contains("catch (e: IOException)") && src.contains("downloadFailure()"))
    }

    @Test
    fun `P0 BaseActivity 未初始化 loadingDialog 时生命周期安全`() {
        val src = codeOnly(source("src/main/java/com/swallow/fly/base/view/BaseActivity.kt"))
        assertTrue("必须提供安全关闭方法", src.contains("private fun dismissLoadingDialogSafely()"))
        assertTrue("必须判断 ::loadingDialog.isInitialized", src.contains("if (::loadingDialog.isInitialized)"))
        val onDestroyBlock = src.substringAfter("override fun onDestroy()").substringBefore("private fun dismissLoadingDialogSafely")
        assertTrue("onDestroy 必须调用安全关闭方法而非直接 dismiss", onDestroyBlock.contains("dismissLoadingDialogSafely()"))
        assertFalse("onDestroy 不得直接调用 loadingDialog.dismiss()", onDestroyBlock.contains("loadingDialog.dismiss()"))
        assertTrue(
            "运行期可定位安全关闭方法",
            BaseActivity::class.java.declaredMethods.any { it.name == "dismissLoadingDialogSafely" }
        )
    }

    @Test
    fun `P0 consumer-rules 不含业务遗留与 ARouter 规则且收窄全局通配`() {
        val rules = source("consumer-rules.pro")
        assertFalse("不得残留 com.sunloto 业务包 keep", rules.contains("com.sunloto"))
        assertFalse("不得残留 ARouter 规则", rules.contains("arouter", ignoreCase = true))
        listOf("**.bean.*", "**.model.*", "**.models.*", "**.entitys.*").forEach { wildcard ->
            assertFalse("不得保留宽泛全局通配 $wildcard", rules.contains(wildcard))
        }
        assertTrue("框架自身 ConfigModule 反射规则仍需保留", rules.contains("com.swallow.fly.base.app.ConfigModule"))
        assertTrue("框架 http 规则仍需保留", rules.contains("com.swallow.fly.http.**"))
    }

    @Test
    fun `P1 MmkvSharedPreferencesAdapter 异常收窄且 MmkvKVStore 支持多进程配置默认关`() {
        val adapterSrc = source("src/main/java/com/swallow/fly/storage/MmkvSharedPreferencesAdapter.kt")
        assertFalse("MmkvSharedPreferencesAdapter 不得 catch Throwable", adapterSrc.contains("catch (_: Throwable)"))
        val catches = Regex("""catch\s*\(_: Exception\)""").findAll(adapterSrc).count()
        assertTrue("MmkvSharedPreferencesAdapter 至少 10 处 catch (_: Exception)，实际=$catches", catches >= 10)
        assertTrue("迁移需有快速空判断", adapterSrc.contains("if (legacyAll.isEmpty())"))

        val storeSrc = codeOnly(source("src/main/java/com/swallow/fly/storage/MmkvKVStore.kt"))
        assertTrue("MmkvKVStore 必须识别多进程开关", storeSrc.contains("kvMultiProcess"))
        assertTrue("MmkvKVStore 必须支持 MULTI_PROCESS_MODE", storeSrc.contains("MULTI_PROCESS_MODE"))
        assertTrue("默认仍用 SINGLE_PROCESS_MODE", storeSrc.contains("SINGLE_PROCESS_MODE"))

        assertFalse("默认多进程开关必须为 false（保兼容）", FoundationConfig.kvMultiProcess)
        FoundationConfig.kvMultiProcess = true
        assertTrue(FoundationConfig.kvMultiProcess)
        @Suppress("DEPRECATION")
        run {
            assertTrue(com.swallow.fly.storage.FoundationConfig.multiProcess)
        }
        FoundationConfig.resetForTest()
        assertFalse(FoundationConfig.kvMultiProcess)
    }

    @Test
    fun `P1 RequestInterceptor 有界请求日志且不再 printStackTrace`() {
        val src = source("src/main/java/com/swallow/fly/http/interceptor/RequestInterceptor.kt")
        assertFalse("不得残留 e.printStackTrace()", src.contains("e.printStackTrace()"))
        assertTrue("应使用 Timber.w 记录日志异常", src.contains("Timber.w("))
        assertTrue("parseParams 必须有界缓冲", src.contains("boundedBuffer") && src.contains("MAX_LOG_BODY_BYTES"))
    }

    @Test
    fun `P1 ARouterManager init 具备 AtomicBoolean 幂等保护`() {
        val src = codeOnly(source("src/main/java/com/hsp/resource/router/ARouterManager.kt"))
        assertTrue("必须使用 AtomicBoolean 幂等标记", src.contains("AtomicBoolean(false)"))
        assertTrue(
            "必须用 compareAndSet 防止重复 init 与重复注册回调",
            src.contains("if (!initialized.compareAndSet(false, true)) return")
        )
        assertEquals(
            "registerActivityLifecycleCallbacks 仅允许出现一次",
            1,
            Regex("registerActivityLifecycleCallbacks").findAll(src).count()
        )
        val field = ARouterManager::class.java.getDeclaredField("initialized")
        assertTrue("字段 initialized 应为 AtomicBoolean", AtomicBoolean::class.java.isAssignableFrom(field.type))
    }

    @Test
    fun `P1 SSLSocketClient 已废弃并保留 ABI 而 RepositoryManager 显式不支持缓存`() {
        val sslSrc = source("src/main/java/com/swallow/fly/http/SSLSocketClient.java")
        assertTrue("SSLSocketClient 类必须标记 @Deprecated", Regex("""@Deprecated\s+public\s+class\s+SSLSocketClient""").containsMatchIn(sslSrc))
        assertTrue("必须带 MITM 安全警告注释", sslSrc.contains("MITM") || sslSrc.contains("中间人"))
        assertTrue(
            "getSSLSocketFactory 必须标记 @Deprecated",
            Regex("""@Deprecated\s+public\s+static\s+javax\.net\.ssl\.SSLSocketFactory\s+getSSLSocketFactory""").containsMatchIn(sslSrc)
        )
        assertTrue(
            "getHostnameVerifier 必须标记 @Deprecated",
            Regex("""@Deprecated\s+public\s+static\s+HostnameVerifier\s+getHostnameVerifier""").containsMatchIn(sslSrc)
        )
        assertTrue(
            "getTrustManager 必须标记 @Deprecated",
            Regex("""@Deprecated\s+public\s+static\s+X509TrustManager\s+getTrustManager""").containsMatchIn(sslSrc)
        )
        assertNotNull(SSLSocketClient::class.java.getMethod("getHostnameVerifier"))
        assertNotNull(SSLSocketClient::class.java.getMethod("getTrustManager"))

        val repo = codeOnly(source("src/main/java/com/swallow/fly/http/manager/RepositoryManager.kt"))
        assertFalse("不得保留 TODO() 实现", repo.contains("TODO(\"Not yet implemented\")"))
        assertTrue("obtainCacheService 应抛显式 UnsupportedOperationException", repo.contains("UnsupportedOperationException"))
    }

    @Test
    fun `P1 代码健康度双感叹号清理与线程安全工具`() {
        listOf(
            "src/main/java/com/swallow/fly/base/view/BaseFragment.kt",
            "src/main/java/com/swallow/fly/db/AppDataBaseManager.kt",
            "src/main/java/com/swallow/fly/http/interceptor/BaseUrlParser.kt",
            "src/main/java/com/swallow/fly/ext/paging/PagingRequestHelper.kt",
            "src/main/java/com/swallow/fly/utils/FileUtils.kt",
            "src/main/java/com/swallow/fly/utils/KeyBordStateUtil.kt",
            "src/main/java/com/swallow/fly/utils/DoubleClickExitHelper.kt",
            "src/main/java/com/swallow/fly/ext/prefs/PrefsExt.kt",
            "src/main/java/com/swallow/fly/http/CoroutineCallAdapterFactory.kt"
        ).forEach { path ->
            val code = codeOnly(source(path))
            assertFalse("$path 不得残留 !! 强解包", code.contains("!!"))
        }

        val baseManager = codeOnly(source("src/main/java/com/swallow/fly/db/AppDataBaseManager.kt"))
        assertTrue("同步方法 save/get/delete 需标记 @Deprecated", baseManager.contains("@Deprecated"))

        val dateUtils = source("src/main/java/com/swallow/fly/utils/DateUtils.kt")
        assertTrue("DateUtils 必须使用 ThreadLocal", dateUtils.contains("ThreadLocal"))
        assertEquals(
            "SimpleDateFormat 只能出现在 ThreadLocal 缓存创建处",
            1,
            Regex("SimpleDateFormat\\(").findAll(dateUtils).count()
        )

        val gsonPrefs = source("src/main/java/com/swallow/fly/ext/GsonPrefs.kt")
        assertTrue("GsonPrefs 必须复用共享 Gson", gsonPrefs.contains("SHARED_GSON"))
        assertEquals(
            "Gson() 应只实例化一次",
            1,
            Regex("""\bGson\(\)""").findAll(codeOnly(gsonPrefs)).count()
        )
    }
}
