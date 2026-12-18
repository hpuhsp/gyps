package com.swallow.fly.base.app.config

import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle

/**
 * 声明式基础配置贡献者（3.0.0-alpha04，替代/补充 `ManifestParser` 反射扫描的可选入口）。
 *
 * 用法一（Hilt）：宿主提供多绑定
 * ```
 * @Module @InstallIn(SingletonComponent::class)
 * abstract class AppConfigModule {
 *     @Binds @IntoSet
 *     abstract fun bindBaseUrlConfig(impl: AppFoundationConfigContributor): FoundationConfigContributor
 * }
 * // Application.onCreate(): FoundationConfigBootstrap.installFromHilt(this)
 * ```
 *
 * 用法二（App Startup / manifest meta-data）：见 [FoundationAppStartupInitializer]。
 *
 * 用法三（兼容）：现有 `ConfigModule` + `ManifestParser` 路径保持不变。
 */
fun interface FoundationConfigContributor {

    /** 向 Builder 写入配置；多个 contributor 按 [priority] 升序依次执行（后写覆盖先写）。 */
    fun configure(context: Context, builder: FoundationConfig.Builder)

    /** 执行顺序，数值越小越先执行；默认 0。 */
    val priority: Int
        get() = 0
}

/** 默认（占位）贡献者：保证 Hilt 的 `Set<FoundationConfigContributor>` 绑定始终可解析。 */
object NoOpFoundationConfigContributor : FoundationConfigContributor {
    override fun configure(context: Context, builder: FoundationConfig.Builder) = Unit
}

/**
 * 声明式配置引导（3.0.0-alpha04）：Hilt / App Startup 两条非反射入口 + 兼容的 contributor 编排。
 */
object FoundationConfigBootstrap {

    /** manifest meta-data：静态 BaseUrl（App Startup 声明式入口）。 */
    const val META_BASE_URL: String = "com.swallow.fly.FOUNDATION_BASE_URL"

    /** manifest meta-data：是否 debug 构建（可选，默认 false）。 */
    const val META_IS_DEBUG: String = "com.swallow.fly.FOUNDATION_IS_DEBUG"

    /**
     * 通过 Hilt EntryPoint 收集 `Set<FoundationConfigContributor>` 并安装配置。
     *
     * 必须在 `@HiltAndroidApp` 宿主进程内、Hilt 组件可用后调用（如 `Application.onCreate`）。
     * 若所有 contributor 都未提供 BaseUrl，则**不安装、不抛异常**（保持启动链路可降级到宿主旧配置路径）。
     *
     * @return true 表示已构建并安装配置；false 表示缺少 BaseUrl 未安装。
     */
    @JvmStatic
    fun installFromHilt(application: android.app.Application): Boolean {
        val entryPoint = dagger.hilt.android.EntryPointAccessors.fromApplication(
            application, FoundationConfigHiltEntryPoint::class.java
        )
        return installFromContributors(application, entryPoint.foundationConfigContributors())
    }

    /**
     * 按优先级执行 contributors 并安装不可变快照；无 BaseUrl 时返回 false 且不安装。
     */
    @JvmStatic
    fun installFromContributors(
        context: Context,
        contributors: Collection<FoundationConfigContributor>
    ): Boolean {
        val builder = FoundationConfig.builder()
        contributors.sortedBy { it.priority }.forEach { it.configure(context, builder) }
        if (!builder.hasBaseUrl()) return false
        FoundationConfig.install(builder.build())
        return true
    }

    /**
     * 兼容/测试友好的顺序编排：直接把 contributors 应用到已有 Builder。
     */
    @JvmStatic
    fun applyContributors(
        context: Context,
        builder: FoundationConfig.Builder,
        contributors: Collection<FoundationConfigContributor>
    ): FoundationConfig.Builder {
        contributors.sortedBy { it.priority }.forEach { it.configure(context, builder) }
        return builder
    }

    /**
     * 从 manifest meta-data 读取静态 BaseUrl（App Startup 入口使用，避免反射扫描 ConfigModule）。
     */
    @JvmStatic
    fun readManifestBaseUrl(context: Context): String? {
        val meta = safeMetaData(context) ?: return null
        val value = meta.getString(META_BASE_URL)?.trim()
        return if (value.isNullOrEmpty()) null else value
    }

    /**
     * 从 manifest meta-data 读取 isDebug（未配置默认 false，release 安全）。
     */
    @JvmStatic
    fun readManifestIsDebug(context: Context): Boolean {
        val meta = safeMetaData(context) ?: return false
        return try {
            meta.getBoolean(META_IS_DEBUG, false)
        } catch (_: Throwable) {
            // 兼容 meta-data 写成字符串 "true"
            meta.getString(META_IS_DEBUG)?.equals("true", ignoreCase = true) ?: false
        }
    }

    private fun safeMetaData(context: Context): Bundle? = try {
        val appInfo = context.packageManager.getApplicationInfo(
            context.packageName, PackageManager.GET_META_DATA
        )
        appInfo.metaData
    } catch (_: Throwable) {
        null
    }
}
