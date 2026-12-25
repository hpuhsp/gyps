package com.swallow.fly.base

import android.app.Application
import android.content.Context
import com.swallow.fly.base.app.AppDelegate
import com.swallow.fly.base.app.config.FoundationConfig
import com.swallow.fly.ext.initLogger
import com.swallow.fly.utils.AppManager
import com.tencent.mmkv.MMKV

/**
 * @Description:
 * @Author:   Hsp
 * @Email:    1101121039@qq.com
 * @CreateTime:     2020/8/21 16:05
 * @UpdateRemark:   更新说明：
 */
abstract class BaseApplication : Application() {
    /**
     * App生命周期代理类
     */
    private var appDelegate: AppDelegate? = null

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        // MMKV 必须在任何注入/KV 读取之前就绪（Hilt 在 super.onCreate 之前就会注入 Application）
        initMMKV(base)
        if (appDelegate == null) this.appDelegate = AppDelegate(base)
        this.appDelegate?.attachBaseContext(base)
        // 3.0.0-alpha05（P0-1）：@HiltAndroidApp 生成的 Hilt_MyApplication.onCreate() 会先执行
        // hiltInternalInject()，再调用 super.onCreate()（即本类 onCreate）。
        // 因此 ConfigModule.applyOptions + FoundationConfig.install 必须在 attachBaseContext 阶段完成，
        // 否则宿主 Application 中依赖网络/配置的 @Inject 字段会在注入期抛 IllegalStateException。
        this.appDelegate?.initGlobalConfig(this)
    }

    override fun onCreate() {
        // 3.0.0-alpha05（P0-1）：幂等保底（attachBaseContext 已安装时为空操作），
        // 确保 ConfigModule.applyOptions + FoundationConfig.install 位于 super.onCreate() 之前；
        // AppLifecycle.onCreate(application) 仍在 super.onCreate() 之后执行（appDelegate.onCreate）。
        appDelegate?.initGlobalConfig(this)
        super.onCreate()
        initLoggerConfig()
        AppManager.getInstance().init(this)
        appDelegate?.onCreate(this)
    }

    /**
     * 初始化MMKV（Phase 3：提前到 attachBaseContext，并做幂等保护）
     */
    private fun initMMKV(context: Context) {
        if (MMKV.getRootDir().isNullOrEmpty()) {
            // attachBaseContext 阶段 Application 尚未 attach，context.applicationContext 恒为 null，
            // 直接传 applicationContext 会让 MMKV.initialize 内的 getFilesDir() 触发 NPE（真机冒烟 Blocker）。
            // 这里使用 attachBaseContext 传入的 base Context；若已是 Application 实例则与其等价。
            MMKV.initialize(context)
        }
    }

    /**
     * can override
     * 初始化日志输出工具类（可根据具体需要进行重写），默认跟随 [FoundationConfig.isDebugEnabled]
     */
    open fun initLoggerConfig() {
        initLogger(FoundationConfig.isDebugEnabled())
    }

    /**
     * 退出
     */
    override fun onTerminate() {
        super.onTerminate()
        appDelegate?.onTerminate(this)
    }
}
