package com.swallow.fly.base.app.config

import android.content.Context
import androidx.startup.Initializer

/**
 * AndroidX App Startup 声明式配置入口（3.0.0-alpha04）。
 *
 * 读取宿主 manifest 的 meta-data（无需反射扫描 `ConfigModule` 实现类）：
 * ```
 * <meta-data android:name="com.swallow.fly.FOUNDATION_BASE_URL" android:value="https://host/" />
 * <meta-data android:name="com.swallow.fly.FOUNDATION_IS_DEBUG" android:value="false" />
 * ```
 *
 * 行为约定（防误伤既有宿主）：
 * - 若 `FoundationConfig` 已被安装（宿主走 `ConfigModule` / 自己 install），本初始化直接 no-op；
 * - 若未配置 `FOUNDATION_BASE_URL`，也直接 no-op（不抛异常阻断启动）。
 *
 * 禁用方式（宿主已自带配置或想手控时机）：在宿主 manifest 用 `tools:node="remove"`
 * 覆盖 `InitializationProvider` 下对应的 `<meta-data>`。
 */
class FoundationAppStartupInitializer : Initializer<Unit> {

    override fun create(context: Context) {
        if (FoundationConfig.currentOrNull() != null) return
        val baseUrl = FoundationConfigBootstrap.readManifestBaseUrl(context) ?: return
        val builder = FoundationConfig.builder().baseurl(baseUrl)
        builder.isDebug(FoundationConfigBootstrap.readManifestIsDebug(context))
        FoundationConfig.install(builder.build())
    }

    override fun dependencies(): List<Class<out Initializer<*>>> = emptyList()
}
