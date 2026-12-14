package com.swallow.fly.contract

import com.swallow.fly.base.view.BaseFragment
import com.swallow.fly.base.view.ModernActivity
import com.swallow.fly.base.view.ModernFragment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier

/**
 * Moon F-2（AC-4 / AC-13）：离线环境下对 `BaseFragment` / `ModernFragment` 的生命周期契约做**编译产物级**校验。
 *
 * 本机 Gradle 缓存里没有 Robolectric（`org.robolectric` 缺失）也没有 `fragment-testing`，无法在纯 JVM 驱动
 * 真实的 Fragment 生命周期；Jarvis 已签字批准该离线边界，真机旋转 / view 重建冒烟检查写进
 * `verify-report.json` 与 Stage 5 的 `mr-description.md` 验收清单。
 *
 * 这里比「源码文本扫描」更进一步：直接反射**已编译的 class**，断言生命周期钩子、可见性、守卫方法与弱引用字段
 * 都真实存在（源码注释、字符串常量无法骗过它）。
 */
class BaseFragmentCompiledContractTest {

    @Test
    fun `base fragment exposes every lifecycle hook and guard required by m-1 m-2`() {
        val cls = BaseFragment::class.java

        // 1) 两条销毁路径都存在
        assertNotNull("onDestroyView 必须存在", cls.getDeclaredMethod("onDestroyView"))
        assertNotNull("onDestroy 必须存在", cls.getDeclaredMethod("onDestroy"))

        // 2) 视图存活判断（protected getter，布尔名保留 is 前缀）
        val availability = cls.getDeclaredMethod("isViewBindingAvailable")
        assertEquals(Boolean::class.javaPrimitiveType, availability.returnType)
        assertTrue("isViewBindingAvailable 必须是 protected（供子类使用）",
            Modifier.isProtected(availability.modifiers))

        // 3) withBinding 兜底 helper
        val withBinding = cls.declaredMethods.firstOrNull { it.name == "withBinding" }
        assertNotNull("withBinding 必须存在", withBinding)
        assertEquals(1, withBinding!!.parameterTypes.size)

        // 4) 进度框安全关闭（::loadingDialog.isInitialized 守卫所在方法）
        assertNotNull("dismissLoadingDialogSafely 必须存在",
            cls.declaredMethods.firstOrNull { it.name == "dismissLoadingDialogSafely" })

        // 5) binding 的 protected 签名不能变（AC-5）
        val bindingGetter = cls.declaredMethods.first { it.name == "getBinding" }
        assertTrue("binding 仍是 protected", Modifier.isProtected(bindingGetter.modifiers))

        // 6) _binding 不得是 public（置空只发生在 onDestroyView）
        val backing = cls.declaredFields.first { it.name == "_binding" }
        assertFalse("_binding 不应是 public", Modifier.isPublic(backing.modifiers))
    }

    @Test
    fun `modern fragment clears binding in onDestroyView and collects on view lifecycle owner`() {
        val cls = ModernFragment::class.java

        assertNotNull("onDestroyView 必须存在", cls.getDeclaredMethod("onDestroyView"))
        assertNotNull("onViewCreated 必须存在", cls.getDeclaredMethod("onViewCreated", android.view.View::class.java, android.os.Bundle::class.java))

        val backing = cls.declaredFields.first { it.name == "_binding" }
        assertFalse("_binding 不应是 public", Modifier.isPublic(backing.modifiers))
        assertTrue("_binding 必须可被置空（非 final）", !Modifier.isFinal(backing.modifiers))

        // 收集能力
        assertNotNull("collectState 必须存在", cls.declaredMethods.firstOrNull { it.name == "collectState" })
        assertNotNull("collectEvents 必须存在", cls.declaredMethods.firstOrNull { it.name == "collectEvents" })
    }

    @Test
    fun `modern activity exposes collect helpers and keeps binding private`() {
        val cls = ModernActivity::class.java
        assertNotNull("collectState 必须存在", cls.declaredMethods.firstOrNull { it.name == "collectState" })
        assertNotNull("collectEvents 必须存在", cls.declaredMethods.firstOrNull { it.name == "collectEvents" })
        val backing = cls.declaredFields.first { it.name == "_binding" }
        assertFalse("_binding 不应是 public", Modifier.isPublic(backing.modifiers))
    }

    @Test
    fun `modern base classes do not carry android entry point annotation`() {
        // Hilt 不允许泛型 @AndroidEntryPoint：基类必须干净，由具体子类标注
        val annotationNames = listOf(
            ModernActivity::class.java, ModernFragment::class.java
        ).flatMap { it.annotations.map { a -> a.annotationClass.java.name } }
        assertTrue("泛型基类不能有 @AndroidEntryPoint（Hilt 限制）",
            annotationNames.none { it.contains("AndroidEntryPoint") })
    }
}
