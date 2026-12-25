package com.swallow.fly.base.app.config

import android.app.Application
import androidx.room.Room
import com.swallow.fly.base.app.AppModule
import com.swallow.fly.db.AppDataBase
import com.swallow.fly.http.BaseUrl
import com.swallow.fly.http.ResponseErrorListener
import com.swallow.fly.http.ResponseErrorListenerImpl
import com.swallow.fly.http.crypto.CryptoProvider
import com.swallow.fly.http.di.ClientModule
import com.swallow.fly.http.di.ImageLoaderInterceptor
import com.swallow.fly.http.error.ErrorDisplayStrategy
import com.swallow.fly.http.error.ErrorMapper
import com.swallow.fly.http.interceptor.GlobalHttpHandler
import com.swallow.fly.http.interceptor.RequestInterceptor
import com.swallow.fly.http.printer.FormatPrinter
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.HttpUrl
import okhttp3.Interceptor
import java.io.File
import javax.inject.Singleton

/**
 * @Description: 兼容入口（3.0.0-alpha03 起为薄壳）。
 *
 * 旧实现在本对象里持有 14 个静态 `private var`，`Builder` 通过 `getInstance(builder)` 就地改写；
 * 现全部迁移到不可变快照 [FoundationConfig]：
 * - `getInstance(builder)` = `FoundationConfig.install(builder.build())`；
 * - 所有 `@Provides` 只读 `FoundationConfig.current()`，本对象**不再保存任何可变状态**；
 * - [Builder] 保留（下游 `ConfigModule.applyOptions(context, builder: GlobalConfigModule.Builder)`
 *   签名不变），内部委托 [FoundationConfig.Builder]，并暴露新配置项（`isDebug` / `cryptoProvider` /
 *   `errorMapper` / `errorDisplayStrategy`）。
 *
 * @Author:   Hsp
 * @Email:    1101121039@qq.com
 * @CreateTime:     2020/9/16 15:53
 * @UpdateRemark:    3.0.0-alpha03：GlobalConfigModule 静态可变状态 → FoundationConfig 不可变 Builder
 */
@Module
@InstallIn(SingletonComponent::class)
object GlobalConfigModule {

    fun builder(): Builder = Builder()

    /**
     * 兼容旧调用：冻结 Builder 并原子安装到 [FoundationConfig]。
     */
    fun getInstance(builder: Builder): GlobalConfigModule {
        FoundationConfig.install(builder.buildConfig())
        return this
    }

    /**
     * 旧版 Builder（保留全部 fluent 方法以避免破坏下游源码/字节码）。
     * 内部委托 [FoundationConfig.Builder]，不再直接写任何静态字段。
     */
    class Builder internal constructor() {

        private val delegate = FoundationConfig.Builder()

        fun baseurl(baseUrl: String?): Builder = apply { delegate.baseurl(baseUrl) }

        fun baseurl(baseUrl: BaseUrl?): Builder = apply { delegate.baseurl(baseUrl) }

        fun globalHttpHandler(handler: GlobalHttpHandler?): Builder = apply {
            delegate.globalHttpHandler(handler)
        }

        fun addInterceptor(interceptor: Interceptor): Builder = apply {
            delegate.addInterceptor(interceptor)
        }

        fun responseErrorListener(listener: ResponseErrorListener?): Builder = apply {
            delegate.responseErrorListener(listener)
        }

        fun cacheFile(cacheFile: File?): Builder = apply { delegate.cacheFile(cacheFile) }

        fun cacheDB(dataBase: AppDataBase): Builder = apply { delegate.cacheDB(dataBase) }

        fun retrofitConfiguration(configuration: ClientModule.RetrofitConfiguration): Builder =
            apply { delegate.retrofitConfiguration(configuration) }

        fun okhttpConfiguration(configuration: ClientModule.OkhttpConfiguration): Builder =
            apply { delegate.okhttpConfiguration(configuration) }

        fun gsonConfiguration(configuration: AppModule.GsonConfiguration?): Builder =
            apply { delegate.gsonConfiguration(configuration) }

        fun printHttpLogLevel(level: RequestInterceptor.Level?): Builder =
            apply { delegate.printHttpLogLevel(level) }

        fun formatPrinter(printer: FormatPrinter?): Builder =
            apply { delegate.formatPrinter(printer) }

        fun imageLoaderInterceptor(interceptor: Interceptor): Builder =
            apply { delegate.imageLoaderInterceptor(interceptor) }

        /** 新增（3.0.0-alpha03）：控制 TheRouter.isDebug 等调试开关（默认 false）。 */
        fun isDebug(value: Boolean): Builder = apply { delegate.isDebug(value) }

        /** 新增（3.0.0-alpha03）：注入业务加解密策略（库不内置密钥）。 */
        fun cryptoProvider(provider: CryptoProvider): Builder = apply { delegate.cryptoProvider(provider) }

        /** 新增（3.0.0-alpha03）：异常 → 结构化错误映射策略。 */
        fun errorMapper(mapper: ErrorMapper): Builder = apply { delegate.errorMapper(mapper) }

        /** 新增（3.0.0-alpha03）：错误展示策略（默认 NoOp；宿主可传 ToastErrorDisplayStrategy）。 */
        fun errorDisplayStrategy(strategy: ErrorDisplayStrategy): Builder =
            apply { delegate.errorDisplayStrategy(strategy) }

        /** 3.0.0-alpha04：超时透传（与 FoundationConfig.Builder 保持一致） */
        fun connectTimeoutMs(timeoutMs: Long): Builder = apply { delegate.connectTimeoutMs(timeoutMs) }

        fun readTimeoutMs(timeoutMs: Long): Builder = apply { delegate.readTimeoutMs(timeoutMs) }

        fun writeTimeoutMs(timeoutMs: Long): Builder = apply { delegate.writeTimeoutMs(timeoutMs) }

        fun callTimeoutMs(timeoutMs: Long): Builder = apply { delegate.callTimeoutMs(timeoutMs) }

        internal fun buildConfig(): FoundationConfig = delegate.build()
    }

    /**
     * ==================================Dagger Hilt实例===============================================
     */
    @Singleton
    @Provides
    fun provideFoundationConfig(): FoundationConfig = FoundationConfig.current()

    @Singleton
    @Provides
    fun provideInterceptors(): List<@JvmSuppressWildcards Interceptor> = FoundationConfig.current().interceptors

    /**
     * 提供 BaseUrl。3.0.0-alpha03 起**不再回落第三方默认地址**：
     * 未配置或不可解析时抛出明确异常（fail-fast）。
     */
    @Singleton
    @Provides
    fun provideBaseUrl(): HttpUrl = FoundationConfig.current().resolveHttpUrl()

    @Singleton
    @Provides
    fun provideGlobalHttpHandler(): GlobalHttpHandler? = FoundationConfig.current().handler

    @Singleton
    @Provides
    fun provideResponseErrorListener(): ResponseErrorListener {
        val config = FoundationConfig.current()
        // P0 修复：不再回退到 no-op 空实现；默认委托统一的
        // ErrorMapper + ErrorDisplayStrategy（并由 ResponseErrorListenerImpl 记录 Timber.w）。
        // 仅当宿主显式提供 errorListener 时才覆盖。
        return config.errorListener ?: ResponseErrorListenerImpl(
            config.errorMapper,
            config.errorDisplayStrategy
        )
    }

    @Singleton
    @Provides
    fun provideErrorMapper(): ErrorMapper = FoundationConfig.current().errorMapper

    @Singleton
    @Provides
    fun provideErrorDisplayStrategy(): ErrorDisplayStrategy =
        FoundationConfig.current().errorDisplayStrategy

    @Singleton
    @Provides
    fun provideCryptoProvider(): CryptoProvider = FoundationConfig.current().cryptoProvider

    @Singleton
    @Provides
    fun provideRetrofitConfiguration(): ClientModule.RetrofitConfiguration? =
        FoundationConfig.current().retrofitConfiguration

    @Singleton
    @Provides
    fun provideOkhttpConfiguration(): ClientModule.OkhttpConfiguration? =
        FoundationConfig.current().okhttpConfiguration

    @Singleton
    @Provides
    fun provideGsonConfiguration(): AppModule.GsonConfiguration? =
        FoundationConfig.current().gsonConfiguration

    @Singleton
    @Provides
    fun providePrintHttpLogLevel(): RequestInterceptor.Level =
        FoundationConfig.current().printHttpLogLevel

    @Singleton
    @Provides
    fun provideFormatPrinter(): FormatPrinter = FoundationConfig.current().formatPrinter

    @Singleton
    @Provides
    fun provideRoomDatabase(application: Application): AppDataBase =
        FoundationConfig.current().dataBase ?: getAppCacheDB(application)

    @ImageLoaderInterceptor
    @Singleton
    @Provides
    fun provideImageLoaderInterceptor(): Interceptor? =
        FoundationConfig.current().imageLoaderInterceptor

    /**
     * 本地缓存数据库默认配置
     */
    private fun getAppCacheDB(application: Application): AppDataBase {
        return Room
            .databaseBuilder(application, AppDataBase::class.java, "fly_cache.db")
            .build()
    }
}
