package com.swallow.fly.contract

import android.content.Context
import com.swallow.fly.base.repository.BaseRepository
import com.swallow.fly.base.repository.ErrorHandler
import com.swallow.fly.base.app.config.FoundationConfig
import com.swallow.fly.base.app.config.GlobalConfigModule
import com.swallow.fly.db.AppDataBase
import com.swallow.fly.db.AppDataBaseManager
import com.swallow.fly.http.GlobalHttpHandlerImpl
import com.swallow.fly.http.interceptor.RequestInterceptor
import com.swallow.fly.http.manager.IRepositoryManager
import com.swallow.fly.http.manager.RepositoryManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.inject.Inject

/**
 * 3.0.0-alpha05（Hilt P0+P1 修复）架构契约测试：
 * 1) P0-1 BaseApplication 初始化时序：FoundationConfig 在 attachBaseContext（Hilt hiltInternalInject 之前）
 *    与 super.onCreate() 之前安装，AppLifecycle.onCreate 保持 super.onCreate() 之后；
 * 2) P0-2 AppDelegate 不再构造 DaggerAppComponent，移除死代码 GlobalConfigModuleEntryPoint，AppComponent 保留 @Deprecated 壳；
 * 3) P0-3 ClientModule 双重 RetrofitUrlManager 装配与可变 Builder @Singleton 修复；
 * 4) P0-4 GlobalHttpHandlerImpl 构造器补 @ApplicationContext；
 * 5) P1 AppRoomModule 直接构造 AppDataBaseManager、RequestInterceptor 构造注入且保留兼容 ABI、
 *    BaseRepository 支持 IRepositoryManager 构造注入并保留 RepositoryManager 重载。
 */
class HiltArchitectureContractTest {

    @After
    fun tearDown() {
        FoundationConfig.resetForTest()
    }

    private fun read(path: String): String = File(path).readText()

    /** 去掉行注释/块注释行，避免契约断言被注释文本误导。 */
    private fun codeOnly(src: String): String = src.lines()
        .filterNot { line ->
            val t = line.trimStart()
            t.startsWith("//") || t.startsWith("*") || t.startsWith("/*")
        }
        .joinToString("\n")

    @Test
    fun `P0-1 BaseApplication 在 Hilt 注入与 super_onCreate 之前安装 FoundationConfig`() {
        val src = codeOnly(read("src/main/java/com/swallow/fly/base/BaseApplication.kt"))
        val attach = src.substringAfter("override fun attachBaseContext").substringBefore("override fun onCreate")
        val onCreate = src.substringAfter("override fun onCreate").substringBefore("private fun initMMKV")

        val attachCallIdx = attach.indexOf("initGlobalConfig(this)")
        assertTrue(
            "attachBaseContext 必须调用 initGlobalConfig(this)：Hilt_MyApplication.onCreate() 的 hiltInternalInject() 早于 BaseApplication.onCreate()",
            attachCallIdx >= 0
        )
        val superAttachIdx = attach.indexOf("super.attachBaseContext(base)")
        assertTrue("attachBaseContext 须先调用 super.attachBaseContext(base)", superAttachIdx in 0 until attachCallIdx)
        val mmkvIdx = attach.indexOf("initMMKV(base)")
        assertTrue("initGlobalConfig 须在 initMMKV(base) 之后调用", mmkvIdx in 0 until attachCallIdx)

        val preSuperIdx = onCreate.indexOf("initGlobalConfig(this)")
        val superOnCreateIdx = onCreate.indexOf("super.onCreate()")
        val lifecycleIdx = onCreate.indexOf("appDelegate?.onCreate(this)")
        assertTrue("onCreate 必须在 super.onCreate() 前调用 initGlobalConfig(this) 幂等保底", preSuperIdx in 0 until superOnCreateIdx)
        assertTrue("AppLifecycle.onCreate 仍须保持 super.onCreate() 之后调用", lifecycleIdx > superOnCreateIdx)
    }

    @Test
    fun `P0-1 模拟宿主 Hilt 注入依赖 FoundationConfig 的字段 预安装后不抛 IllegalStateException`() {
        // 未安装前，@Provides provideFoundationConfig / provideBaseUrl 会因 FoundationConfig.current() fail-fast 抛异常
        assertThrows(IllegalStateException::class.java) { GlobalConfigModule.provideFoundationConfig() }

        // 预安装（等价 BaseApplication.attachBaseContext / onCreate 前 initGlobalConfig 的效果）
        GlobalConfigModule.getInstance(
            GlobalConfigModule.builder()
                .baseurl("https://example.invalid/")
                .isDebug(false)
        )
        val cfg = GlobalConfigModule.provideFoundationConfig()
        assertEquals("https://example.invalid/", cfg.resolveHttpUrl().toString())
        assertEquals("https://example.invalid/", GlobalConfigModule.provideBaseUrl().toString())
        assertNotNull(GlobalConfigModule.provideInterceptors())
    }

    @Test
    fun `P0-2 AppDelegate 不再构造 DaggerAppComponent 且移除死代码 EntryPoint`() {
        val delegate = codeOnly(read("src/main/java/com/swallow/fly/base/app/AppDelegate.kt"))
        assertFalse("AppDelegate 不得再引用 DaggerAppComponent", delegate.contains("DaggerAppComponent"))
        assertFalse("AppDelegate 不得再保留 GlobalConfigModuleEntryPoint 死代码", delegate.contains("GlobalConfigModuleEntryPoint"))
        assertTrue(delegate.contains("fun initGlobalConfig(application: Application)"))
        assertTrue("initGlobalConfig 必须幂等", delegate.contains("if (globalConfigInitialized) return"))

        val onCreateBlock = delegate
            .substringAfter("override fun onCreate(application: Application)")
            .substringBefore("private fun getGlobalConfigModule")
        val initIdx = onCreateBlock.indexOf("initGlobalConfig(application)")
        val lifecycleIdx = onCreateBlock.indexOf("lifecycle.onCreate(application)")
        assertTrue("AppDelegate.onCreate 必须先确保配置已安装", initIdx >= 0)
        assertTrue("AppLifecycle.onCreate 必须在配置安装之后执行", lifecycleIdx > initIdx)

        val component = read("src/main/java/com/swallow/fly/base/app/AppComponent.kt")
        assertTrue("AppComponent 必须保留 @Deprecated 兼容壳", component.contains("@Deprecated"))
        assertTrue("AppComponent 接口本体必须保留", component.contains("interface AppComponent"))
    }

    @Test
    fun `P0-3 ClientModule 只装配一次 RetrofitUrlManager 且 Builder 不再 Singleton`() {
        val src = read("src/main/java/com/swallow/fly/http/di/ClientModule.kt")
        val occurrences = Regex("""RetrofitUrlManager\.getInstance\(\)\.with\(builder\)""").findAll(src).count()
        assertEquals("RetrofitUrlManager.with(builder) 只允许出现一次（禁止重复装配）", 1, occurrences)
        assertFalse(
            "@Singleton 不得修饰 provideRetrofitBuilder（可变 Builder 不可共享单例）",
            Regex("""@Singleton\s*\r?\n\s*@Provides\s*\r?\n\s*fun provideRetrofitBuilder""").containsMatchIn(src)
        )
        assertFalse(
            "@Singleton 不得修饰 provideClientBuilder（可变 Builder 不可共享单例）",
            Regex("""@Singleton\s*\r?\n\s*@Provides\s*\r?\n\s*fun provideClientBuilder""").containsMatchIn(src)
        )
        assertTrue(src.contains("fun provideRetrofitBuilder(): Retrofit.Builder"))
        assertTrue(src.contains("fun provideClientBuilder(): OkHttpClient.Builder"))
    }

    @Test
    fun `P0-4 GlobalHttpHandlerImpl 构造器直接注入声明 ApplicationContext`() {
        val src = read("src/main/java/com/swallow/fly/http/GlobalHttpHandlerImpl.kt")
        assertTrue("须导入 dagger.hilt.android.qualifiers.ApplicationContext", src.contains("import dagger.hilt.android.qualifiers.ApplicationContext"))
        assertTrue("构造器 context 参数必须标注 @ApplicationContext", src.contains("@ApplicationContext val context: Context"))
        assertNotNull(
            "构造器 JVM 签名保持 (Context) 不变",
            GlobalHttpHandlerImpl::class.java.getDeclaredConstructor(Context::class.java)
        )
    }

    @Test
    fun `P1 AppRoomModule 移除冗余 provide 统一走 AppDataBaseManager 构造注入`() {
        val src = read("src/main/java/com/swallow/fly/db/AppRoomModule.kt")
        assertFalse("不得再保留冗余 provideAppDataBaseManager", src.contains("provideAppDataBaseManager"))
        assertFalse("AppRoomModule 不得再保留 @Provides", codeOnly(src).contains("@Provides"))
        assertFalse("不得再走 SingletonHolderSingleArg.getInstance 第二真相源", src.contains("AppDataBaseManager.getInstance"))
        assertNotNull(
            "构造器 ABI 必须保留",
            AppDataBaseManager::class.java.getDeclaredConstructor(AppDataBase::class.java)
        )
        val managerSrc = read("src/main/java/com/swallow/fly/db/AppDataBaseManager.kt")
        assertTrue(
            "兼容 companion getInstance 必须标记 @Deprecated",
            managerSrc.contains("@Deprecated(\"请通过 Hilt @Inject 获取单例")
        )
    }

    @Test
    fun `P1 RequestInterceptor 标准构造注入 保留无参兼容与 ABI 字段 且消除非必要强解包`() {
        val injectedCtor = RequestInterceptor::class.java.declaredConstructors
            .firstOrNull { it.isAnnotationPresent(Inject::class.java) }
        assertNotNull("必须存在 @Inject 构造器", injectedCtor)
        assertEquals("Hilt 构造注入应包含 handler/printer/level 三个参数", 3, injectedCtor!!.parameterCount)
        assertNotNull(
            "兼容旧的无参构造必须保留",
            RequestInterceptor::class.java.declaredConstructors.firstOrNull { it.parameterCount == 0 }
        )
        val fieldNames = RequestInterceptor::class.java.declaredFields.map { it.name }
        listOf("mHandler", "mPrinter", "printLevel").forEach {
            assertTrue("兼容字段 $it 必须保留（ABI）", fieldNames.contains(it))
        }
        val injectFieldCount = RequestInterceptor::class.java.declaredFields
            .count { it.isAnnotationPresent(Inject::class.java) }
        assertEquals("不得再保留 @Inject 字段（消除构造 + 字段混合注入）", 0, injectFieldCount)

        val src = read("src/main/java/com/swallow/fly/http/interceptor/RequestInterceptor.kt")
        assertFalse("不得使用 request.body!! 强解包", src.contains("request.body!!"))
        assertFalse("不得使用 mHandler!! 强解包", src.contains("mHandler!!"))
    }

    @Test
    fun `P1 BaseRepository 支持 IRepositoryManager 构造注入 同时保留 RepositoryManager 重载`() {
        assertNotNull(
            "RepositoryManager 构造器必须保留（ABI）",
            BaseRepository::class.java.getDeclaredConstructor(RepositoryManager::class.java)
        )
        assertNotNull(
            "必须新增 IRepositoryManager 接口构造器",
            BaseRepository::class.java.getDeclaredConstructor(IRepositoryManager::class.java)
        )
        assertNotNull("无参构造必须保留（alpha02 兼容）", BaseRepository::class.java.getDeclaredConstructor())

        val repo = InterfaceRepo(FakeManager())
        assertEquals("fake-service", repo.fetchString())
        assertEquals("mapped", repo.handleError(RuntimeException("boom"))?.message)
    }

    private class FakeManager : IRepositoryManager, ErrorHandler {
        @Suppress("UNCHECKED_CAST")
        override fun <T> obtainRetrofitService(service: Class<T>): T = "fake-service" as T

        @Suppress("UNCHECKED_CAST")
        override fun <T> obtainCacheService(cache: Class<T>): T = "fake-cache" as T

        override fun clearAllCache() = Unit

        override fun getContext(): Context? = null

        override fun handleResponseError(cause: Throwable?): Throwable =
            IllegalStateException("mapped")
    }

    private class InterfaceRepo(manager: IRepositoryManager) : BaseRepository(manager) {
        fun fetchString(): String = obtainService(String::class.java)
    }
}
