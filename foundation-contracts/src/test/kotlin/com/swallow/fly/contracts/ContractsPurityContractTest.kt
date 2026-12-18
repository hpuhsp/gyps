package com.swallow.fly.contracts

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 架构守卫：`:foundation-contracts` 必须是**纯 Kotlin/JVM** 模块（零 Android/AndroidX/MMKV/Gson/Hilt/OkHttp 依赖），
 * 这是 KMM & 插件化前置基石。任何人把 Android 耦合带进本模块，这里立即失败。
 */
class ContractsPurityContractTest {

    private fun contractsSourceFiles(): List<File> {
        val cwd = File(System.getProperty("user.dir") ?: ".")
        val moduleDir = if (File(cwd, "src/main").isDirectory) cwd else cwd.parentFile
        return File(moduleDir, "src/main").walkTopDown()
            .filter { it.isFile && (it.extension == "kt" || it.extension == "java") }
            .toList()
    }

    private val forbidden = listOf(
        "import android.",
        "import androidx.",
        "import com.tencent.mmkv",
        "import com.google.gson",
        "import dagger.",
        "import javax.inject",
        "import okhttp3",
        "import retrofit2",
        "import org.json",
        "android.content.Context",
        "android.util."
    )

    @Test
    fun `contracts 模块只含零 Android 耦合的纯 Kotlin 源码`() {
        val files = contractsSourceFiles()
        assertTrue("foundation-contracts 不应为空", files.isNotEmpty())
        files.forEach { file ->
            val text = file.readText()
            forbidden.forEach { token ->
                assertFalse(
                    "${file.name} 包含禁止的 Android/框架依赖: $token",
                    text.contains(token)
                )
            }
        }
        // 最小契约集合必须真实存在，防止被删空却测试仍过
        val names = files.map { it.name }.toSet()
        listOf(
            "HttpResult.kt", "BaseResponse.kt", "HttpError.kt", "ErrorDisplayStrategy.kt",
            "CryptoProvider.kt", "RetryPolicy.kt", "KVStore.kt", "AsyncKeyValueStore.kt",
            "StorageNamespace.kt", "PagingUiState.kt", "ResponseErrorListener.kt"
        ).forEach { required ->
            assertTrue("纯契约文件缺失: $required（当前=$names）", names.contains(required))
        }
    }

    @Test
    fun `contracts 模块构建脚本声明 java-library 与 kotlin jvm 且无 android 插件`() {
        val cwd = File(System.getProperty("user.dir") ?: ".")
        val moduleDir = if (File(cwd, "src/main").isDirectory) cwd else cwd.parentFile
        val gradle = File(moduleDir, "build.gradle").readText()
        assertTrue(gradle.contains("id 'java-library'"))
        assertTrue(gradle.contains("kotlin.jvm"))
        assertFalse("不得应用 Android 插件", gradle.contains("com.android."))
        assertFalse("不得依赖 Android 库", gradle.contains("androidx."))
    }
}
