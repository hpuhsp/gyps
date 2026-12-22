package com.swallow.fly.contract

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * `BaseFragment` / `ModernFragment` 生命周期契约。
 *
 * 说明：本机离线环境没有 Robolectric（`org.robolectric` 未在 Gradle 缓存中），
 * 无法在纯 JVM 里真正驱动 Fragment 生命周期，因此这里用**源码契约断言**锁定
 * Moon m-1 / m-2 要求的四条结构：
 *  1. `_binding = null` 必须在 `onDestroyView()` 内（不在 `onDestroy()`）；
 *  2. 观察者必须绑 `viewLifecycleOwner`，且不再用 `@SuppressLint("FragmentLiveDataObserve")` 压制；
 *  3. `loadingDialog.dismiss()` 必须经 `::loadingDialog.isInitialized` 守卫，且在 `onDestroyView` 与 `onDestroy` 都调用；
 *  4. 新增 `isViewBindingAvailable` / `withBinding` 供下游做空安全访问（`binding?.xxx` 对非空 getter 无效）。
 *
 * 真机运行时抽查在 Stage 2C（comp-android 的 4 个 `check_sign` Fragment）执行。
 */
class BaseFragmentLifecycleContractTest {

    private val moduleDir = File(".")

    private fun source(rel: String): String = File(moduleDir, rel).readText()

    private fun swallowSource(rel: String): String = File("../swallow", rel).readText()

    private val baseFragment by lazy {
        source("src/main/java/com/swallow/fly/base/view/BaseFragment.kt")
    }

    private val modernFragment by lazy {
        swallowSource("src/main/java/com/swallow/fly/base/view/ModernFragment.kt")
    }

    private fun blockOf(text: String, signature: String): String {
        val start = text.indexOf(signature)
        assertTrue("未找到 $signature", start >= 0)
        val open = text.indexOf('{', start)
        var depth = 0
        for (i in open until text.length) {
            when (text[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return text.substring(open, i + 1)
                }
            }
        }
        return text.substring(open)
    }

    @Test
    fun `binding is cleared in onDestroyView not onDestroy`() {
        val onDestroyView = blockOf(baseFragment, "override fun onDestroyView()")
        assertTrue("_binding 必须在 onDestroyView 里置空", onDestroyView.contains("_binding = null"))

        val onDestroy = blockOf(baseFragment, "override fun onDestroy()")
        assertFalse("_binding 不应在 onDestroy 才置空", onDestroy.contains("_binding = null"))
    }

    @Test
    fun `page state observer is bound to viewLifecycleOwner`() {
        assertTrue(
            "pageStateEvent 必须 observe(viewLifecycleOwner)",
            baseFragment.contains("pageStateEvent.observe(viewLifecycleOwner")
        )
        assertFalse(
            "不应再出现 observe(this, ...) 的旧写法",
            baseFragment.contains("pageStateEvent.observe(this")
        )
        assertFalse(
            "不应再用 @SuppressLint(\"FragmentLiveDataObserve\") 压制告警",
            baseFragment.contains("@SuppressLint(\"FragmentLiveDataObserve\")")
        )
    }

    @Test
    fun `loading dialog dismissal is guarded and happens on both destroy paths`() {
        assertTrue(
            "必须存在 ::loadingDialog.isInitialized 守卫",
            baseFragment.contains("if (::loadingDialog.isInitialized)")
        )
        assertTrue(
            "onDestroyView 必须关闭进度框（防 view 重建时 dialog 泄漏）",
            blockOf(baseFragment, "override fun onDestroyView()").contains("dismissLoadingDialogSafely()")
        )
        assertTrue(
            "onDestroy 也必须关闭进度框",
            blockOf(baseFragment, "override fun onDestroy()").contains("dismissLoadingDialogSafely()")
        )
        // 裸调用只允许出现在 dismissLoadingDialogSafely 内部（外面必须经过守卫）
        val dismissCalls = Regex("""loadingDialog\.dismiss\(\)""").findAll(baseFragment).count()
        assertEquals("loadingDialog.dismiss() 只应出现一次（在守卫内部），实际=$dismissCalls", 1, dismissCalls)
    }

    @Test
    fun `provides view binding availability helpers without changing binding signature`() {
        assertTrue(baseFragment.contains("protected val isViewBindingAvailable: Boolean"))
        assertTrue(baseFragment.contains("protected fun withBinding(block: (VB) -> Unit)"))
        assertTrue(
            "binding 的 protected 签名必须保持不变",
            baseFragment.contains("protected val binding: VB")
        )
    }

    @Test
    fun `modern fragment clears binding in onDestroyView and registers no event bus`() {
        assertTrue(
            blockOf(modernFragment, "override fun onDestroyView()").contains("_binding = null")
        )
        assertTrue("ModernFragment 必须绑 viewLifecycleOwner", modernFragment.contains("viewLifecycleOwner"))
        assertFalse("Modern 基类不应默认注册 EventBus", modernFragment.contains("EventBus.getDefault().register"))
    }

    @Test
    fun `modern activity does not register event bus and uses view model delegate`() {
        val modernActivity = swallowSource("src/main/java/com/swallow/fly/base/view/ModernActivity.kt")
        assertFalse("ModernActivity 不应默认注册 EventBus", modernActivity.contains("EventBus.getDefault().register"))
        assertTrue("应使用 repeatOnLifecycle(STARTED) 收集", modernActivity.contains("repeatOnLifecycle"))
        assertFalse("不应通过反射推导 modelClass", modernActivity.contains("ParameterizedType"))
    }
}
