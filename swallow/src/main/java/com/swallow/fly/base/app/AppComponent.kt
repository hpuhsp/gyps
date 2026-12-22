package com.swallow.fly.base.app

import android.app.Application
import com.swallow.fly.base.app.config.GlobalConfigModule
import dagger.BindsInstance

/**
 * @Description:
 * @Author:   Hsp
 * @Email:    1101121039@qq.com
 * @CreateTime:     2020/9/16 19:41
 * @UpdateRemark:   更新说明：
 */
/**
 * 已废弃的原生 Dagger 组件壳（3.0.0-alpha05 起 AppDelegate 不再构造/注入它）。
 * 仅保留类型与注解，维持下游源码/字节码兼容；计划在 4.0 移除。
 * 3.0.0-alpha10：移除无用 @Component/@Singleton，避免 KSP 继续生成死代码 DaggerAppComponent。
 */
@Deprecated("3.0.0-alpha05：AppDelegate 已移除 DaggerAppComponent 空转，请使用 Hilt；本壳仅作兼容保留，4.0 移除")
interface AppComponent {

    fun inject(delegate: AppDelegate)

    interface HiltFactory {
        @BindsInstance
        fun application(application: Application): HiltFactory

        fun globalConfigModule(globalConfigModule: GlobalConfigModule): HiltFactory

        fun build(): AppComponent
    }
}