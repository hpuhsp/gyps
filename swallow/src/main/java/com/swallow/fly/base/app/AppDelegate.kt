package com.swallow.fly.base.app

import android.app.Application
import android.content.Context
import com.swallow.fly.base.app.parse.ManifestParser
import com.swallow.fly.base.app.config.GlobalConfigModule

/**
 * @Description:
 * @Author:   Hsp
 * @Email:    1101121039@qq.com
 * @CreateTime:     2020/8/30 9:57
 * @UpdateRemark:   3.0.0-alpha10：移除无效 @Singleton（AppDelegate 非 Hilt 单例，由 BaseApplication 手动持有）
 */
class AppDelegate(val context: Context) : AppLifecycle {
    private val mAppLifecycleList = ArrayList<AppLifecycle>()
    private var mModules: List<ConfigModule> = ManifestParser(context).parse()
    private var globalConfigInitialized = false

    init {
        //用反射, 将 AndroidManifest.xml 中带有 ModuleConfig 标签的 class 转成对象集合（List<ModuleConfig>）
        //遍历之前获得的集合, 执行每一个 ModuleConfig 实现类的某些方法
        for (module in mModules) {
            module.injectModulesLifecycle(context, mAppLifecycleList)
        }
    }

    override fun attachBaseContext(base: Context) {
        for (lifecycle in mAppLifecycleList) {
            lifecycle.attachBaseContext(base)
        }
    }

    /**
     * 3.0.0-alpha05（P0-1）：预安装 FoundationConfig（ConfigModule.applyOptions + FoundationConfig.install）。
     *
     * 由 BaseApplication 在 `super.onCreate()` / Hilt `hiltInternalInject()` 之前调用；
     * 幂等：重复调用不会重复执行 applyOptions。
     */
    fun initGlobalConfig(application: Application) {
        if (globalConfigInitialized) return
        getGlobalConfigModule(application, mModules)
        globalConfigInitialized = true
    }

    override fun onCreate(application: Application) {
        // 3.0.0-alpha05（P0-2）：不再构造废弃的 DaggerAppComponent；配置由 initGlobalConfig 完成（幂等）。
        initGlobalConfig(application)
        // 执行所有模块的初始化步骤
        for (lifecycle in mAppLifecycleList) {
            lifecycle.onCreate(application)
        }
    }

    /**
     * 将app的全局配置信息封装进module(使用Dagger注入到需要配置信息的地方)
     * 需要在AndroidManifest中声明[ConfigModule]的实现类,和Glide的配置方式相似
     *
     * @return GlobalConfigModule
     */
    private fun getGlobalConfigModule(
        context: Context,
        modules: List<ConfigModule>
    ): GlobalConfigModule {
        val builder: GlobalConfigModule.Builder = GlobalConfigModule.builder()
        //遍历 ConfigModule 集合, 给全局配置 GlobalConfigModule 添加参数
        for (module in modules) {
            module.applyOptions(context, builder)
        }
        return GlobalConfigModule.getInstance(builder)
    }

    override fun onTerminate(application: Application) {
        if (!mAppLifecycleList.isNullOrEmpty()) {
            for (lifecycle in mAppLifecycleList) {
                lifecycle.onTerminate(application)
            }
        }
    }
}