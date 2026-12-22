package com.swallow.fly.contract

import com.swallow.fly.base.app.config.FoundationConfig
import com.swallow.fly.base.view.BaseActivity
import com.swallow.fly.http.SSLSocketClient
import com.swallow.fly.storage.FoundationConfig as LegacyStorageFoundationConfig
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Wave 8（gyps 3.0.0-alpha08）：随外迁类迁入 foundation-legacy-compat 的旧基类/兼容壳契约测试。
 *
 * 覆盖：BaseActivity/BaseFragment 生命周期与 Toast 脱钩、SSLSocketClient @Deprecated + ABI、
 * storage.FoundationConfig 兼容壳运行时委托、CustomProgressDialog 无 ScreenUtils 死引用、
 * legacy manifest/consumer-rules 承接、资源归属 legacy。
 */
class LegacyCompatContractTest {

    private fun read(rel: String): String = File(rel).readText()

    private fun codeOnly(src: String): String = src.lines()
        .filterNot { line ->
            val t = line.trimStart()
            t.startsWith("//") || t.startsWith("*") || t.startsWith("/*")
        }
        .joinToString("\n")

    @After
    fun tearDown() {
        FoundationConfig.resetForTest()
    }

    @Test
    fun `storage FoundationConfig 兼容壳运行时委托 canonical`() {
        val legacySrc = read("src/main/java/com/swallow/fly/storage/FoundationConfig.kt")
        assertTrue("legacy 对象必须标注 @Deprecated", legacySrc.contains("@Deprecated"))
        assertTrue(
            "legacy 必须委托到 base.app.config.FoundationConfig",
            legacySrc.contains("com.swallow.fly.base.app.config.FoundationConfig.kvBackend")
        )

        @Suppress("DEPRECATION")
        run {
            FoundationConfig.kvBackend = FoundationConfig.KvBackend.LEGACY_SP_ONLY
            assertEquals(FoundationConfig.KvBackend.LEGACY_SP_ONLY, FoundationConfig.kvBackend)
            assertEquals(
                LegacyStorageFoundationConfig.KvBackend.LEGACY_SP_ONLY,
                LegacyStorageFoundationConfig.kvBackend
            )
            LegacyStorageFoundationConfig.kvBackend =
                LegacyStorageFoundationConfig.KvBackend.MMKV_DUAL_WRITE
            assertEquals(FoundationConfig.KvBackend.MMKV_DUAL_WRITE, FoundationConfig.kvBackend)

            FoundationConfig.migrateFromSp = false
            assertFalse(LegacyStorageFoundationConfig.migrateFromSp)
            LegacyStorageFoundationConfig.migrateFromSp = true
            assertTrue(FoundationConfig.migrateFromSp)

            FoundationConfig.resetForTest()
            @Suppress("DEPRECATION")
            run {
                assertFalse(LegacyStorageFoundationConfig.multiProcess)
                FoundationConfig.kvMultiProcess = true
                assertTrue(LegacyStorageFoundationConfig.multiProcess)
            }
        }
    }

    @Test
    fun `P0 BaseActivity 未初始化 loadingDialog 时生命周期安全且 hideDialog 安全`() {
        val src = codeOnly(read("src/main/java/com/swallow/fly/base/view/BaseActivity.kt"))
        assertTrue("必须提供安全关闭方法", src.contains("private fun dismissLoadingDialogSafely()"))
        assertTrue("必须判断 ::loadingDialog.isInitialized", src.contains("if (::loadingDialog.isInitialized)"))
        val onDestroyBlock = src.substringAfter("override fun onDestroy()").substringBefore("private fun dismissLoadingDialogSafely")
        assertTrue("onDestroy 必须调用安全关闭方法", onDestroyBlock.contains("dismissLoadingDialogSafely()"))
        assertFalse("onDestroy 不得直接调用 loadingDialog.dismiss()", onDestroyBlock.contains("loadingDialog.dismiss()"))
        val hideDialog = Regex("""open fun hideDialog\(\)\s*\{([^}]*)\}""").find(src)
        assertNotNull("应存在 open fun hideDialog()", hideDialog)
        val hideBody = hideDialog!!.groupValues[1]
        assertTrue("hideDialog 必须调用 dismissLoadingDialogSafely()", hideBody.contains("dismissLoadingDialogSafely()"))
        assertFalse("hideDialog 不得直接调用 loadingDialog.dismiss()", hideBody.contains("loadingDialog.dismiss()"))
        assertTrue(
            "运行期可定位安全关闭方法",
            BaseActivity::class.java.declaredMethods.any { it.name == "dismissLoadingDialogSafely" }
        )
    }

    @Test
    fun `BaseActivity 与 BaseFragment 源码零 ToastUtils 依赖并切换 ToastExt`() {
        val activity = read("src/main/java/com/swallow/fly/base/view/BaseActivity.kt")
        val fragment = read("src/main/java/com/swallow/fly/base/view/BaseFragment.kt")
        assertFalse("BaseActivity 不得引用 ToastUtils", activity.contains("ToastUtils"))
        assertFalse("BaseActivity 不得引用 com.blankj.utilcode", activity.contains("com.blankj.utilcode"))
        assertTrue("BaseActivity 应使用 gyps toastOnMain", activity.contains("toastOnMain"))
        assertFalse("BaseFragment 不得引用 ToastUtils", fragment.contains("ToastUtils"))
        assertFalse("BaseFragment 不得引用 com.blankj.utilcode", fragment.contains("com.blankj.utilcode"))
        assertTrue("BaseFragment 应使用 gyps toastOnMain", fragment.contains("toastOnMain"))
    }

    @Test
    fun `P1 SSLSocketClient 已废弃并保留 ABI`() {
        val sslSrc = read("src/main/java/com/swallow/fly/http/SSLSocketClient.kt")
        assertTrue(
            "SSLSocketClient object 必须标记 @Deprecated",
            Regex("""@Deprecated(?:\([^)]*\))?\s+object\s+SSLSocketClient""").containsMatchIn(sslSrc)
        )
        assertTrue("必须带 MITM 安全警告注释", sslSrc.contains("MITM") || sslSrc.contains("中间人"))
        assertTrue(
            "getSSLSocketFactory 必须 @JvmStatic 且标记 @Deprecated",
            Regex("""@JvmStatic\s+@Deprecated(?:\([^)]*\))?\s+fun\s+getSSLSocketFactory\s*\(\s*\)""").containsMatchIn(sslSrc)
        )
        assertTrue(
            "getHostnameVerifier 必须 @JvmStatic 且标记 @Deprecated",
            Regex("""@JvmStatic\s+@Deprecated(?:\([^)]*\))?\s+fun\s+getHostnameVerifier\s*\(\s*\)""").containsMatchIn(sslSrc)
        )
        assertTrue(
            "getTrustManager 必须 @JvmStatic 且标记 @Deprecated",
            Regex("""@JvmStatic\s+@Deprecated(?:\([^)]*\))?\s+fun\s+getTrustManager\s*\(\s*\)""").containsMatchIn(sslSrc)
        )
        assertNotNull(SSLSocketClient::class.java.getMethod("getHostnameVerifier"))
        assertNotNull(SSLSocketClient::class.java.getMethod("getTrustManager"))
    }

    @Test
    fun `CustomProgressDialog 无 ScreenUtils 死引用且资源归属 legacy`() {
        val dialog = read("src/main/java/com/swallow/fly/widget/CustomProgressDialog.kt")
        assertFalse("CustomProgressDialog 不得再引用 ScreenUtils（import/代码）", codeOnly(dialog).contains("ScreenUtils"))
        assertTrue("必须使用 legacy namespace R", dialog.contains("com.swallow.fly.legacy.compat.R"))
        assertTrue("loading layout 必须迁入 legacy", File("src/main/res/layout/base_loading_progress.xml").isFile)
        assertTrue("loading anim 必须迁入 legacy", File("src/main/res/anim/anim_loading.xml").isFile)
        assertTrue("loading bg 必须迁入 legacy", File("src/main/res/drawable/shape_loading_bg.xml").isFile)
        assertTrue("loading 旋转图必须迁入 legacy", File("src/main/res/drawable-xxhdpi/ic_taiji_circle.png").isFile)
        assertFalse("swallow 不应再保留 loading 布局", File("../swallow/src/main/res/layout/base_loading_progress.xml").exists())
    }

    @Test
    fun `legacy manifest 与 consumer-rules 承接 5 项权限及旧规则`() {
        val manifest = read("src/main/AndroidManifest.xml")
        listOf(
            "android.permission.WRITE_EXTERNAL_STORAGE",
            "android.permission.READ_EXTERNAL_STORAGE",
            "android.permission.ACCESS_WIFI_STATE",
            "android.permission.CHANGE_WIFI_STATE",
            "android.permission.READ_PHONE_STATE"
        ).forEach { assertTrue("legacy manifest 缺少 $it", manifest.contains(it)) }

        val rules = read("consumer-rules.pro")
        listOf(
            "com.swallow.fly.base.view.BaseActivity",
            "org.greenrobot.eventbus.Subscribe",
            "pub.devrel.easypermissions.AfterPermissionGranted",
            "com.swallow.fly.base.app.config.GlobalConfiguration",
            "-dontwarn org.apache.http.**"
        ).forEach { assertTrue("legacy consumer-rules 缺少 $it", rules.contains(it)) }

        val swallowRules = File("../swallow/consumer-rules.pro").readText()
        listOf(
            "com.swallow.fly.base.view.BaseActivity",
            "org.greenrobot.eventbus.Subscribe",
            "pub.devrel.easypermissions.AfterPermissionGranted",
            "com.swallow.fly.base.app.config.GlobalConfiguration",
            "-dontwarn org.apache.http.**"
        ).forEach { assertFalse("swallow consumer-rules 不应再保留 $it", swallowRules.contains(it)) }
    }
}
