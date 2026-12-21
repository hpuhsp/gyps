package com.hsp.resource.router

import android.app.Activity
import android.app.Application
import android.net.Uri
import android.os.Bundle
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentManager
import com.swallow.fly.base.app.config.FoundationConfig
import com.therouter.TheRouter
import com.therouter.router.Navigator
import java.util.concurrent.atomic.AtomicBoolean

/**
 * @Description: 路由门面。Phase 2 起底层实现由 ARouter 切换为 TheRouter 1.4.0-rc1，
 *               对外仍保留 ARouterManager.init / inject 的调用形态，业务侧无需改动调用点。
 *               跳转请用 [build]；Uri 重载在 [TheRouterCompat]（TheRouter 1.4.0-rc1 没有 build(Uri)）。
 * @Author:   Hsp
 * @Email:    1101121039@qq.com
 * @CreateTime:     2020/8/27 9:50
 * @UpdateRemark:   Phase 2：ARouter → TheRouter（KSP，零 kapt）
 */
object ARouterManager {
    /** 3.0.0-alpha06：process 级幂等保护，防止重复 init / 重复注册 ActivityLifecycleCallbacks。 */
    private val initialized = AtomicBoolean(false)

    /**
     * 可配置模块初始化操作。
     *
     * 3.0.0-alpha03：`TheRouter.isDebug` 不再硬编码为 `true`，改为读取
     * [com.swallow.fly.base.app.config.FoundationConfig.isDebug]（默认 `false`，release 安全）；
     * 宿主在 Application 初始化阶段通过 `FoundationConfig.Builder.isDebug(BuildConfig.DEBUG)` 打开调试。
     */
    fun init(app: Application) {
        init(app, FoundationConfig.currentOrNull()?.isDebug ?: false)
    }

    /**
     * 显式指定 debug 开关的初始化重载（新增，3.0.0-alpha03）。
     */
    fun init(app: Application, debug: Boolean) {
        if (!initialized.compareAndSet(false, true)) return
        TheRouter.isDebug = debug
        TheRouter.init(app)
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                handleActivity(activity)
            }

            override fun onActivityStarted(activity: Activity) {

            }

            override fun onActivityResumed(activity: Activity) {

            }

            override fun onActivityPaused(activity: Activity) {

            }

            override fun onActivityStopped(activity: Activity) {

            }

            override fun onActivitySaveInstanceState(p0: Activity, p1: Bundle) {

            }

            override fun onActivityDestroyed(activity: Activity) {

            }
        })
    }

    /**
     * 参数注入（TheRouter 的 inject 处理 @Autowired 字段），语义等价于旧 ARouter.getInstance().inject(...)
     */
    fun inject(target: Any) {
        TheRouter.inject(target)
    }

    /**
     * 以 path 构建跳转（等价于旧 ARouter.build(path)）
     */
    fun build(path: String): Navigator = TheRouter.build(path)

    /**
     * 必须实现ARouterInjectable接口
     */
    private fun handleActivity(activity: Activity) {
        if (activity is ARouterInjectable) {
            ///注入路由参数
            TheRouter.inject(activity)
        }
        if (activity is FragmentActivity) {
            activity.supportFragmentManager.registerFragmentLifecycleCallbacks(
                object : FragmentManager.FragmentLifecycleCallbacks() {
                    override fun onFragmentCreated(
                        fm: FragmentManager,
                        f: Fragment,
                        savedInstanceState: Bundle?
                    ) {
                        if (f is ARouterInjectable) {
                            ///注入路由参数
                            TheRouter.inject(f)
                        }
                    }
                }, true
            )
        }
    }
}

/**
 * 迁移兼容层：TheRouter 1.4.0-rc1 只提供 build(String) / build(Intent)，没有 build(Uri)。
 * 下游（comp-android / smartfactory / LivestockFarmingHub）历史代码里的 build(Uri) 统一改用这里，
 * 保持行为一致（Uri 转字符串后由 TheRouter 解析 path 与 query 参数）。
 */
object TheRouterCompat {

    fun build(uri: Uri): Navigator = TheRouter.build(uri.toString())

    fun build(path: String): Navigator = TheRouter.build(path)

    /**
     * Fragment 获取规范：不要写 `TheRouter.build(path).navigation() as? Fragment`
     * （navigation 返回 Unit，永远拿不到 Fragment），一律用 createFragment()。
     */
    fun createFragment(path: String): Fragment? = TheRouter.build(path).createFragment<Fragment>()
}
