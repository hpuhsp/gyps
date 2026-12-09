package com.swallow.gyps

import com.therouter.TheRouter
import com.iflytek.cloud.SpeechConstant
import com.iflytek.cloud.SpeechUtility
import com.swallow.fly.base.BaseApplication
import com.swallow.fly.ext.initLogger
import com.swallow.gyps.common.AppConfig
import dagger.hilt.android.HiltAndroidApp

/**
 * @Description:
 * @Author:   Hsp
 * @Email:    1101121039@qq.com
 * @CreateTime:     2020/11/19 11:24
 * @UpdateRemark:   更新说明：
 */
@HiltAndroidApp
class MyApplication : BaseApplication() {
    override fun onCreate() {
        super.onCreate()
        initMscSdk()
        initARouterConfig()
    }

    /**
     * 初始化讯飞SDK
     */
    private fun initMscSdk() {
        SpeechUtility.createUtility(this, "${SpeechConstant.APPID}=${AppConfig.MSC_APP_ID}")
    }

    override fun initLoggerConfig() {
//        initLogger(BuildConfig.DEBUG)
    }

    /**
     * 初始化ARouter路由框架（可根据具体需要进行重写）
     */
    private fun initARouterConfig() {
        // Phase 2：ARouter → TheRouter（KSP），调试日志开关由 TheRouter.isDebug 控制
        TheRouter.isDebug = true
        TheRouter.init(this)
    }
}