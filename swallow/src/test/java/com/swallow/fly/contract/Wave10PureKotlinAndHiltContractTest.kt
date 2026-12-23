package com.swallow.fly.contract

import com.swallow.fly.http.Preconditions
import com.swallow.fly.utils.AppManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.lang.reflect.Modifier

/**
 * Wave 10（gyps 3.0.0-alpha10）契约测试：
 * 1) 全仓目标模块（foundation-contracts/swallow/foundation-legacy-compat/app）0 个 `.java` 文件；
 * 2) Hilt 细节收敛：AppDelegate 无 @Singleton、AppComponent 无 @Component（不再生成 DaggerAppComponent）、
 *    3 处冗余 @Provides 已移除、双轨静态入口 companion 标 @Deprecated；
 * 3) Preconditions & AppManager 为纯 Kotlin 且保留 @JvmStatic 静态 ABI/重载；
 * 4) SSLSocketClient 已转 Kotlin（object + @JvmStatic + @Deprecated + MITM 警告）。
 */
class Wave10PureKotlinAndHiltContractTest {

    private fun read(path: String): String = File(path).readText()

    private fun codeOnly(src: String): String = src.lines()
        .filterNot { line ->
            val t = line.trimStart()
            t.startsWith("//") || t.startsWith("*") || t.startsWith("/*")
        }
        .joinToString("\n")

    @Test
    fun `目标模块全部纯 Kotlin 0 个 java 文件`() {
        val roots = listOf(
            "../foundation-contracts/src",
            "src",
            "../foundation-legacy-compat/src",
            "../app/src"
        )
        val javaFiles = roots.flatMap { root ->
            File(root).walkTopDown()
                .filter { it.isFile && it.extension == "java" }
                .map { it.invariantSeparatorsPath }
                .toList()
        }
        assertTrue("目标模块仍存在 .java 文件：$javaFiles", javaFiles.isEmpty())
        listOf(
            "src/main/java/com/swallow/fly/http/Preconditions.kt",
            "src/main/java/com/swallow/fly/utils/AppManager.kt",
            "../foundation-legacy-compat/src/main/java/com/swallow/fly/http/SSLSocketClient.kt"
        ).forEach { path ->
            assertTrue("缺少 Kotlin 实现：$path", File(path).isFile)
        }
        listOf(
            "src/main/java/com/swallow/fly/http/Preconditions.java",
            "src/main/java/com/swallow/fly/utils/AppManager.java",
            "../foundation-legacy-compat/src/main/java/com/swallow/fly/http/SSLSocketClient.java"
        ).forEach { path ->
            assertFalse("旧 Java 文件必须删除：$path", File(path).exists())
        }
    }

    @Test
    fun `Hilt 冗余 Provides 与无效 Singleton 已清理且 AppComponent 不再触发 Dagger 生成`() {
        val appModule = codeOnly(read("src/main/java/com/swallow/fly/base/app/AppModule.kt"))
        assertFalse("AppModule 不得再含 provideRepositoryManager", appModule.contains("provideRepositoryManager"))
        assertFalse("AppModule 不得再含 @Provides", appModule.contains("@Provides"))

        val roomModule = codeOnly(read("src/main/java/com/swallow/fly/db/AppRoomModule.kt"))
        assertFalse("AppRoomModule 不得再含 provideAppDataBaseManager", roomModule.contains("provideAppDataBaseManager"))
        assertFalse("AppRoomModule 不得再含 @Provides", roomModule.contains("@Provides"))

        val repoModule = read("src/main/java/com/swallow/fly/http/di/RepositoryModule.kt")
        assertFalse("RepositoryModule 不得再含 provideUserInfoRepository", repoModule.contains("provideUserInfoRepository"))
        assertTrue("RepositoryModule 必须保留 provideSharedPreferences", repoModule.contains("provideSharedPreferences"))

        val delegate = codeOnly(read("src/main/java/com/swallow/fly/base/app/AppDelegate.kt"))
        assertFalse("AppDelegate 不得再标注 @Singleton", delegate.contains("@Singleton"))
        assertFalse("AppDelegate 不得引入 javax.inject.Singleton", delegate.contains("javax.inject.Singleton"))

        val appComponent = codeOnly(read("src/main/java/com/swallow/fly/base/app/AppComponent.kt"))
        assertFalse("AppComponent 不得再标注 @Component（避免生成死代码 DaggerAppComponent）", appComponent.contains("@Component("))
        assertFalse("AppComponent 不得再标注 @Singleton", appComponent.contains("@Singleton"))
        assertTrue("AppComponent 必须保留 @Deprecated 壳", appComponent.contains("@Deprecated"))
        assertTrue("AppComponent 接口本体必须保留", appComponent.contains("interface AppComponent"))
        assertTrue("HiltFactory 兼容接口必须保留", appComponent.contains("interface HiltFactory"))
        assertFalse("保留的 HiltFactory 不得再带 @Component 注解", appComponent.contains("@Component"))

        listOf(
            "../app/src/main/java/com/swallow/gyps/app/GlobalConfiguration.kt",
            "../app/src/main/java/com/swallow/gyps/app/HttpHandlerImpl.kt",
            "../app/src/main/java/com/swallow/gyps/app/AppLifecycleImpl.kt"
        ).forEach { path ->
            val src = codeOnly(read(path))
            assertFalse("示例 $path 不得再标注无效 @Singleton", src.contains("@Singleton"))
        }

        val dbManager = read("src/main/java/com/swallow/fly/db/AppDataBaseManager.kt")
        assertTrue("AppDataBaseManager companion 需标 @Deprecated", dbManager.contains("@Deprecated(\"请通过 Hilt @Inject 获取单例"))
        val localShare = read("src/main/java/com/swallow/fly/http/cache/LocalShareResource.kt")
        assertTrue("LocalShareResource companion 需标 @Deprecated", localShare.contains("@Deprecated(\"请通过 Hilt @Inject 获取单例"))
        val baseRepo = read("src/main/java/com/swallow/fly/base/repository/BaseRepository.kt")
        assertTrue("BaseRepository 兼容字段 @Deprecated @Inject repositoryManager 必须保留", baseRepo.contains("repositoryManager"))
        assertTrue("BaseRepository 字段注入必须保留 @Deprecated", baseRepo.contains("@Deprecated"))
        val holder = read("src/main/java/com/swallow/fly/utils/SingletonHolderSingleArg.kt")
        assertTrue(
            "SingletonHolderSingleArg.getInstance 必须标记 @Deprecated，确保调用方稳定触发弃用告警",
            holder.contains("@Deprecated(\"请通过 Hilt @Inject 获取单例，避免绕过 Hilt 图产生第二实例；4.0 移除\")")
        )
    }

    @Test
    fun `Preconditions 纯 Kotlin 保留 JvmStatic ABI 与重载`() {
        val cls = Preconditions::class.java
        val staticMethods = cls.declaredMethods.filter { Modifier.isStatic(it.modifiers) }
        val byName = staticMethods.groupBy { it.name }
        listOf(
            "checkArgument", "checkState", "checkNotNull",
            "checkElementIndex", "checkPositionIndex", "checkPositionIndexes", "format"
        ).forEach { name ->
            assertTrue("Preconditions 缺少 @JvmStatic 方法 $name", byName.containsKey(name))
        }
        assertEquals("checkArgument 必须有 3 个重载", 3, byName.getValue("checkArgument").size)
        assertEquals("checkState 必须有 3 个重载", 3, byName.getValue("checkState").size)
        assertEquals("checkNotNull 必须有 3 个重载", 3, byName.getValue("checkNotNull").size)
        assertEquals("checkElementIndex 必须有 2 个重载", 2, byName.getValue("checkElementIndex").size)
        assertEquals("checkPositionIndex 必须有 2 个重载", 2, byName.getValue("checkPositionIndex").size)
        val objectArrayClass = arrayOf<Any?>().javaClass
        assertTrue("format 必须为 @JvmStatic", Modifier.isStatic(cls.getMethod("format", String::class.java, objectArrayClass).modifiers))

        // 行为兼容实测
        Preconditions.checkArgument(true)
        assertThrows(IllegalArgumentException::class.java) { Preconditions.checkArgument(false) }
        val ia = assertThrows(IllegalArgumentException::class.java) {
            Preconditions.checkArgument(false, "bad %s", "x")
        }
        assertEquals("bad x", ia.message)
        Preconditions.checkState(true)
        assertThrows(IllegalStateException::class.java) { Preconditions.checkState(false, "state") }
        assertEquals("ok", Preconditions.checkNotNull("ok"))
        assertThrows(NullPointerException::class.java) { Preconditions.checkNotNull<String>(null) }
        val npe = assertThrows(NullPointerException::class.java) {
            Preconditions.checkNotNull<String>(null, "missing %s", "arg")
        }
        assertEquals("missing arg", npe.message)
        assertEquals(1, Preconditions.checkElementIndex(1, 2))
        assertThrows(IndexOutOfBoundsException::class.java) { Preconditions.checkElementIndex(2, 2) }
        assertEquals(2, Preconditions.checkPositionIndex(2, 2))
        assertThrows(IndexOutOfBoundsException::class.java) { Preconditions.checkPositionIndexes(2, 1, 3) }
        assertEquals("a [b, c]", Preconditions.format("%s", "a", "b", "c"))
    }

    @Test
    fun `AppManager 纯 Kotlin 保留 JvmStatic getInstance 常量与接口 ABI`() {
        val cls = AppManager::class.java
        val getInstance = cls.getMethod("getInstance")
        assertTrue("getInstance 必须为 @JvmStatic", Modifier.isStatic(getInstance.modifiers))
        val constantField = cls.getField("IS_NOT_ADD_ACTIVITY_LIST")
        assertTrue("IS_NOT_ADD_ACTIVITY_LIST 必须为 static final", Modifier.isStatic(constantField.modifiers) && Modifier.isFinal(constantField.modifiers))
        assertEquals("is_not_add_activity_list", constantField.get(null))
        assertEquals("is_not_add_activity_list", AppManager.IS_NOT_ADD_ACTIVITY_LIST)

        val instance = AppManager.getInstance()
        assertSame("getInstance 必须单例", instance, AppManager.getInstance())

        // 兼容构造器私有（保留 private constructor 语义）
        val ctor = cls.getDeclaredConstructor()
        assertTrue("AppManager 构造器必须为 private", Modifier.isPrivate(ctor.modifiers))

        // 方法/重载 ABI 保留（Android 类型仅反射签名，不实际调用）
        assertNotNull(cls.getMethod("init", android.app.Application::class.java))
        assertNotNull(cls.getMethod("startActivity", android.content.Intent::class.java))
        assertNotNull(cls.getMethod("startActivity", Class::class.java))
        assertNotNull(cls.getMethod("release"))
        assertNotNull(cls.getMethod("setCurrentActivity", android.app.Activity::class.java))
        assertNotNull(cls.getMethod("getCurrentActivity"))
        assertNotNull(cls.getMethod("getTopActivity"))
        assertNotNull(cls.getMethod("getActivityList"))
        assertNotNull(cls.getMethod("addActivity", android.app.Activity::class.java))
        assertNotNull(cls.getMethod("removeActivity", android.app.Activity::class.java))
        assertNotNull(cls.getMethod("removeActivity", Int::class.javaPrimitiveType))
        assertNotNull(cls.getMethod("killActivity", Class::class.java))
        assertNotNull(cls.getMethod("activityInstanceIsLive", android.app.Activity::class.java))
        assertNotNull(cls.getMethod("activityClassIsLive", Class::class.java))
        assertNotNull(cls.getMethod("findActivity", Class::class.java))
        assertNotNull(cls.getMethod("killAll"))
        assertNotNull(cls.getMethod("killAll", emptyArray<Class<*>>().javaClass))
        assertNotNull(cls.getMethod("killAll", emptyArray<String>().javaClass))
        assertNotNull(cls.getMethod("appExit"))
        assertNotNull(cls.getMethod("killAppProcess"))

        val listener = AppManager.HandleListener::class.java
        assertTrue("HandleListener 必须保留", listener.isInterface)
        assertNotNull(listener.getMethod("handleMessage", AppManager::class.java, android.os.Message::class.java))
        val source = read("src/main/java/com/swallow/fly/utils/AppManager.kt")
        assertTrue("HandleListener 必须标注 @Deprecated", source.contains("@Deprecated(\"历史回调接口"))
    }

    @Test
    fun `SSLSocketClient 已纯 Kotlin 化且保留静态 ABI 与安全警告`() {
        val src = read("../foundation-legacy-compat/src/main/java/com/swallow/fly/http/SSLSocketClient.kt")
        assertTrue(src.contains("object SSLSocketClient"))
        assertTrue(src.contains("@Deprecated"))
        assertTrue("三个公开静态方法均须 @JvmStatic", Regex("""@JvmStatic""").findAll(src).count() >= 3)
        assertTrue("必须保留 MITM 安全警告", src.contains("MITM") && src.contains("中间人"))
        listOf("getSSLSocketFactory", "getHostnameVerifier", "getTrustManager").forEach { name ->
            assertTrue(
                "$name 必须保留 @JvmStatic fun 签名",
                Regex("""@JvmStatic\s+@Deprecated(?:\([^)]*\))?\s+fun\s+$name\s*\(""").containsMatchIn(src)
            )
        }
    }
}
