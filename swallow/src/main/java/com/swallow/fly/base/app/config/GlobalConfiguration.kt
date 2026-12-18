package com.swallow.fly.base.app.config

import android.content.Context
import com.google.gson.GsonBuilder
import com.swallow.fly.base.app.AppLifecycle
import com.swallow.fly.base.app.AppModule
import com.swallow.fly.base.app.ConfigModule
import com.swallow.fly.http.ResponseErrorListenerImpl
import com.swallow.fly.http.di.ClientModule
import okhttp3.OkHttpClient

/**
 * 库内默认全局配置（**仅兼容示例**，3.0.0-alpha04 起不再随 `swallow` AAR manifest 自动注册）。
 *
 * 背景：旧版 `swallow/AndroidManifest.xml` 自动把本类注册为 `ConfigModule`，且这里硬编码
 * 第三方公共 API 地址作为兜底（评审 P1 遗留：库不应绑定第三方默认地址）。
 * 3.0.0-alpha04：
 * - 自动注册已从库 manifest 删除；
 * - 第三方默认地址兜底已删除；宿主必须显式配置 BaseUrl
 *   （`ConfigModule` 的 `applyOptions` 里 `builder.baseurl(...)`，或声明式 Hilt / App Startup 入口）；
 * - 本类保留以兼容仍显式引用它的宿主源码，但已 @Deprecated。
 */
@Deprecated(
    "3.0.0-alpha04：库不再自动注册默认 ConfigModule，也不再提供第三方默认地址兜底；请使用宿主的 ConfigModule 或 FoundationConfigBootstrap/FoundationAppStartupInitializer 声明式入口"
)
class GlobalConfiguration : ConfigModule {

    override fun applyOptions(context: Context?, builder: GlobalConfigModule.Builder) {
        // 3.0.0-alpha04：已删除第三方默认地址兜底。
        // 宿主若显式注册本类，必须在自己的 ConfigModule 中设置 baseurl，否则 FoundationConfig.build() fail-fast。
        builder
            .responseErrorListener(context?.let { ResponseErrorListenerImpl(it) })
            .gsonConfiguration(object : AppModule.GsonConfiguration {
                override fun configGson(context: Context?, builder: GsonBuilder?) {
                    //这里可以自己自定义配置Gson的参数，支持将序列化key为object的map,默认只能序列化key为string的map
                    builder?.serializeNulls()
                        ?.enableComplexMapKeySerialization()
                }
            })
            .okhttpConfiguration(object : ClientModule.OkhttpConfiguration {
                override fun configOkhttp(context: Context, builder: OkHttpClient.Builder) {
//                    RetrofitUrlManager.getInstance().with(builder)
                }
            })
    }

    override fun injectModulesLifecycle(context: Context, lifecycleList: ArrayList<AppLifecycle>) {

    }
}