package com.swallow.fly.base.app.config

import com.swallow.fly.base.app.AppModule
import com.swallow.fly.db.AppDataBase
import com.swallow.fly.http.BaseUrl
import com.swallow.fly.http.Preconditions
import com.swallow.fly.http.ResponseErrorListener
import com.swallow.fly.http.crypto.CryptoProvider
import com.swallow.fly.http.crypto.NoOpCryptoProvider
import com.swallow.fly.http.di.ClientModule
import com.swallow.fly.http.error.DefaultErrorMapper
import com.swallow.fly.http.error.ErrorDisplayStrategy
import com.swallow.fly.http.error.ErrorMapper
import com.swallow.fly.http.error.NoOpErrorDisplayStrategy
import com.swallow.fly.http.interceptor.GlobalHttpHandler
import com.swallow.fly.http.interceptor.RequestInterceptor
import com.swallow.fly.http.printer.DefaultFormatPrinter
import com.swallow.fly.http.printer.FormatPrinter
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import java.io.File
import java.util.Collections

/**
 * 不可变的基础框架配置（3.0.0-alpha03，P1 重构）。
 *
 * 取代旧 `GlobalConfigModule` 的 14 个静态 `var` 与「Builder 就地改写单例」模式：
 * - [Builder] 收集配置，[Builder.build] 产出**不可变快照**（列表做防御性拷贝）；
 * - 快照通过 [install] 原子替换（唯一一处 `@Volatile` 引用），[current] 供 Hilt `@Provides` 读取；
 * - 配置缺项不再静默回落到 第三方默认地址：`baseurl` 未配置时 [build] 直接抛
 *   [IllegalStateException]，启动即失败并给出可操作信息（Moon F-A5）。
 *
 * 兼容：`GlobalConfigModule.Builder` 保留为委托包装，`ConfigModule.applyOptions` 签名不变。
 */
class FoundationConfig private constructor(
    val apiUrl: HttpUrl?,
    val baseUrl: BaseUrl?,
    val handler: GlobalHttpHandler?,
    val interceptors: List<Interceptor>,
    val errorListener: ResponseErrorListener?,
    val retrofitConfiguration: ClientModule.RetrofitConfiguration?,
    val okhttpConfiguration: ClientModule.OkhttpConfiguration?,
    val gsonConfiguration: AppModule.GsonConfiguration?,
    val printHttpLogLevel: RequestInterceptor.Level,
    val formatPrinter: FormatPrinter,
    val cacheFile: File?,
    val dataBase: AppDataBase?,
    val imageLoaderInterceptor: Interceptor?,
    /** 是否 debug 构建：控制 TheRouter.isDebug 等调试开关（默认 false，release 安全）。 */
    val isDebug: Boolean,
    /** 加解密策略；默认 [NoOpCryptoProvider]（不内置密钥，宿主按需注入）。 */
    val cryptoProvider: CryptoProvider,
    /** 异常 → 结构化错误映射策略；默认 [DefaultErrorMapper]。 */
    val errorMapper: ErrorMapper,
    /** 错误展示策略；默认 [NoOpErrorDisplayStrategy]（库不直接弹 UI）。 */
    val errorDisplayStrategy: ErrorDisplayStrategy
) {

    /**
     * 解析最终 BaseUrl：优先 [baseUrl]（动态域名），否则 [apiUrl]（静态）；都没有则失败。
     */
    fun resolveHttpUrl(): HttpUrl {
        baseUrl?.url()?.let { return it }
        apiUrl?.let { return it }
        throw IllegalStateException(
            "FoundationConfig 未配置有效的 BaseUrl：请在 Application 初始化阶段通过 " +
                "GlobalConfigModule.Builder.baseurl(String|BaseUrl) 或 FoundationConfig.Builder 配置后再使用网络能力"
        )
    }

    class Builder {

        private var apiUrl: HttpUrl? = null
        private var baseUrl: BaseUrl? = null
        private var handler: GlobalHttpHandler? = null
        private val interceptors: MutableList<Interceptor> = ArrayList()
        private var responseErrorListener: ResponseErrorListener? = null
        private var retrofitConfiguration: ClientModule.RetrofitConfiguration? = null
        private var okhttpConfiguration: ClientModule.OkhttpConfiguration? = null
        private var gsonConfiguration: AppModule.GsonConfiguration? = null
        private var printHttpLogLevel: RequestInterceptor.Level = RequestInterceptor.Level.ALL
        private var formatPrinter: FormatPrinter = DefaultFormatPrinter()
        private var cacheFile: File? = null
        private var dataBase: AppDataBase? = null
        private var imageLoaderInterceptor: Interceptor? = null
        private var isDebug: Boolean = false
        private var cryptoProvider: CryptoProvider = NoOpCryptoProvider
        private var errorMapper: ErrorMapper = DefaultErrorMapper()
        private var errorDisplayStrategy: ErrorDisplayStrategy = NoOpErrorDisplayStrategy

        fun baseurl(baseUrl: String?): Builder {
            if (baseUrl.isNullOrEmpty()) {
                throw NullPointerException("BaseUrl can not be empty")
            }
            apiUrl = baseUrl.toHttpUrlOrNull()
            return this
        }

        fun baseurl(baseUrl: BaseUrl?): Builder {
            this.baseUrl = Preconditions.checkNotNull(
                baseUrl,
                BaseUrl::class.java.canonicalName + "can not be null."
            )
            return this
        }

        fun globalHttpHandler(handler: GlobalHttpHandler?): Builder {
            this.handler = handler
            return this
        }

        /**
         * 追加一个业务拦截器（**累加**；旧 GlobalConfigModule.Builder 每次调用会清空之前添加的拦截器，
         * 3.0.0-alpha03 起修正为累加语义，且会真正接入 OkHttpClient）。
         */
        fun addInterceptor(interceptor: Interceptor): Builder {
            interceptors.add(interceptor)
            return this
        }

        fun responseErrorListener(listener: ResponseErrorListener?): Builder {
            responseErrorListener = listener
            return this
        }

        fun cacheFile(cacheFile: File?): Builder {
            this.cacheFile = cacheFile
            return this
        }

        fun cacheDB(dataBase: AppDataBase): Builder {
            this.dataBase = dataBase
            return this
        }

        fun retrofitConfiguration(retrofitConfiguration: ClientModule.RetrofitConfiguration): Builder {
            this.retrofitConfiguration = retrofitConfiguration
            return this
        }

        fun okhttpConfiguration(okhttpConfiguration: ClientModule.OkhttpConfiguration): Builder {
            this.okhttpConfiguration = okhttpConfiguration
            return this
        }

        fun gsonConfiguration(gsonConfiguration: AppModule.GsonConfiguration?): Builder {
            this.gsonConfiguration = gsonConfiguration
            return this
        }

        fun printHttpLogLevel(printHttpLogLevel: RequestInterceptor.Level?): Builder {
            this.printHttpLogLevel = Preconditions.checkNotNull(
                printHttpLogLevel,
                "The printHttpLogLevel can not be null, use RequestInterceptor.Level.NONE instead."
            ) ?: RequestInterceptor.Level.NONE
            return this
        }

        fun formatPrinter(formatPrinter: FormatPrinter?): Builder {
            this.formatPrinter = Preconditions.checkNotNull(
                formatPrinter,
                FormatPrinter::class.java.canonicalName + "can not be null."
            ) ?: DefaultFormatPrinter()
            return this
        }

        fun imageLoaderInterceptor(interceptor: Interceptor): Builder {
            this.imageLoaderInterceptor = interceptor
            return this
        }

        fun isDebug(value: Boolean): Builder {
            this.isDebug = value
            return this
        }

        fun cryptoProvider(provider: CryptoProvider): Builder {
            this.cryptoProvider = provider
            return this
        }

        fun errorMapper(mapper: ErrorMapper): Builder {
            this.errorMapper = mapper
            return this
        }

        fun errorDisplayStrategy(strategy: ErrorDisplayStrategy): Builder {
            this.errorDisplayStrategy = strategy
            return this
        }

        /**
         * 产出不可变快照。**必须至少配置一种 BaseUrl**（静态 `baseurl(String)` 或动态 `baseurl(BaseUrl)`），
         * 否则抛 [IllegalStateException]（不再静默回落到第三方默认地址）。
         */
        fun build(): FoundationConfig {
            if (apiUrl == null && baseUrl == null) {
                throw IllegalStateException(
                    "FoundationConfig 缺少 BaseUrl：请在 ConfigModule.applyOptions 中调用 " +
                        "builder.baseurl(\"https://your-host/\") 或 builder.baseurl(BaseUrl)；" +
                        "3.0.0-alpha03 起不再回落到 第三方默认地址"
                )
            }
            return FoundationConfig(
                apiUrl = apiUrl,
                baseUrl = baseUrl,
                handler = handler,
                interceptors = Collections.unmodifiableList(ArrayList(interceptors)),
                errorListener = responseErrorListener,
                retrofitConfiguration = retrofitConfiguration,
                okhttpConfiguration = okhttpConfiguration,
                gsonConfiguration = gsonConfiguration,
                printHttpLogLevel = printHttpLogLevel,
                formatPrinter = formatPrinter,
                cacheFile = cacheFile,
                dataBase = dataBase,
                imageLoaderInterceptor = imageLoaderInterceptor,
                isDebug = isDebug,
                cryptoProvider = cryptoProvider,
                errorMapper = errorMapper,
                errorDisplayStrategy = errorDisplayStrategy
            )
        }
    }

    companion object {

        @Volatile
        private var installed: FoundationConfig? = null

        @JvmStatic
        fun builder(): Builder = Builder()

        /** 原子安装配置快照（多次调用以后一次为准；配置对象本身不可变）。 */
        @JvmStatic
        fun install(config: FoundationConfig) {
            installed = config
        }

        /** 读取当前配置；未安装时抛出明确错误（fail-fast，不静默回落默认值）。 */
        @JvmStatic
        fun current(): FoundationConfig =
            installed ?: throw IllegalStateException(
                "FoundationConfig 尚未安装：请在 Application.onCreate() 的 AppDelegate 初始化链路" +
                    "（GlobalConfigModule.getInstance(builder) / FoundationConfig.install(config)）完成配置"
            )

        @JvmStatic
        fun currentOrNull(): FoundationConfig? = installed

        @JvmStatic
        fun isDebugEnabled(): Boolean = installed?.isDebug ?: false

        /** 仅供单测隔离：清空已安装配置。 */
        @JvmStatic
        fun resetForTest() {
            installed = null
        }
    }
}
