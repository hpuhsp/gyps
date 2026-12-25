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
    /**
     * 网络日志级别。未显式调用 [Builder.printHttpLogLevel] 时默认随 [isDebug] 联动：
     * debug=false → [RequestInterceptor.Level.NONE]（release 不留 HTTP 明文日志），
     * debug=true → [RequestInterceptor.Level.ALL]；显式设置始终优先。
     */
    val printHttpLogLevel: RequestInterceptor.Level,
    val formatPrinter: FormatPrinter,
    val cacheFile: File?,
    val dataBase: AppDataBase?,
    /**
     * 图片加载（Glide）专用拦截器，通过 `@ImageLoaderInterceptor` 限定符暴露给 Glide 模块。
     *
     * 归属边界：dream-whale **不内置、不注册**任何全局 `@AppGlideModule`，也不自动生成
     * `GeneratedAppGlideModuleImpl`，避免与宿主或 `flysdk:base` 的 Glide 模块冲突。
     * 该拦截器由 `flysdk:base` 的 `FlyGlideModule` 或宿主自己的 `@GlideModule` 消费
     * （Glide 仅允许一个 `@AppGlideModule`）；当前也不提供 `LibraryGlideModule`，以免与
     * 下游自定义 OkHttp loader / Registry 产生重复替换风险，计划在 4.0 统一 Glide 装配方案。
     */
    val imageLoaderInterceptor: Interceptor?,
    /** 是否 debug 构建：控制 TheRouter.isDebug 等调试开关（默认 false，release 安全）。 */
    val isDebug: Boolean,
    /** 加解密策略；默认 [NoOpCryptoProvider]（不内置密钥，宿主按需注入）。 */
    val cryptoProvider: CryptoProvider,
    /** 异常 → 结构化错误映射策略；默认 [DefaultErrorMapper]。 */
    val errorMapper: ErrorMapper,
    /** 错误展示策略；默认 [NoOpErrorDisplayStrategy]（库不直接弹 UI）。 */
    val errorDisplayStrategy: ErrorDisplayStrategy,
    /** OkHttp 连接超时（毫秒，3.0.0-alpha04 起可配置，默认 10s）。 */
    val connectTimeoutMs: Long,
    /** OkHttp 读取超时（毫秒，默认 10s）。 */
    val readTimeoutMs: Long,
    /** OkHttp 写入超时（毫秒，默认 10s；3.0.0-alpha04 补齐）。 */
    val writeTimeoutMs: Long,
    /** OkHttp 整体调用超时（毫秒，默认 30s；3.0.0-alpha04 补齐，防「读一字节缓一秒」永久挂起）。 */
    val callTimeoutMs: Long
) {

    /**
     * KV 存储后端开关（3.0.0-alpha04 从已废弃的 `com.swallow.fly.storage.FoundationConfig` 合并而来）。
     * [KVStoreFactory] 唯一读取本开关；旧包名对象保留为 @Deprecated 委托壳。
     */
    enum class KvBackend {
        /** MMKV 为主，旧 SharedPreferences 镜像双写（默认，灰度期推荐） */
        MMKV_DUAL_WRITE,

        /** 只走旧 SharedPreferences，完全关闭 MMKV（回滚开关） */
        LEGACY_SP_ONLY
    }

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
        /** null 表示未显式指定，[build] 时按 [isDebug] 自动联动 NONE/ALL。 */
        private var printHttpLogLevel: RequestInterceptor.Level? = null
        private var formatPrinter: FormatPrinter = DefaultFormatPrinter()
        private var cacheFile: File? = null
        private var dataBase: AppDataBase? = null
        private var imageLoaderInterceptor: Interceptor? = null
        private var isDebug: Boolean = false
        private var cryptoProvider: CryptoProvider = NoOpCryptoProvider
        private var errorMapper: ErrorMapper = DefaultErrorMapper()
        private var errorDisplayStrategy: ErrorDisplayStrategy = NoOpErrorDisplayStrategy
        private var connectTimeoutMs: Long = DEFAULT_CONNECT_TIMEOUT_MS
        private var readTimeoutMs: Long = DEFAULT_READ_TIMEOUT_MS
        private var writeTimeoutMs: Long = DEFAULT_WRITE_TIMEOUT_MS
        private var callTimeoutMs: Long = DEFAULT_CALL_TIMEOUT_MS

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

        /**
         * 显式指定 HTTP 日志级别（覆盖 `isDebug` 自动联动）。
         * 传 null 会抛出明确异常；关闭日志请显式传 [RequestInterceptor.Level.NONE]。
         */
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

        /**
         * 注入图片加载（Glide）专用拦截器（由 `@ImageLoaderInterceptor` 限定符暴露）。
         *
         * 注意：dream-whale 不自带全局 `@AppGlideModule`，宿主与 `flysdk:base` 只能存在一个
         * `@AppGlideModule`；本库不提供 `LibraryGlideModule`，4.0 再统一装配，避免与下游冲突。
         */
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

        /** 3.0.0-alpha04：OkHttp 超时配置（毫秒）。传 0 表示不限制。 */
        fun connectTimeoutMs(timeoutMs: Long): Builder {
            this.connectTimeoutMs = requireNonNegative(timeoutMs, "connectTimeoutMs")
            return this
        }

        fun readTimeoutMs(timeoutMs: Long): Builder {
            this.readTimeoutMs = requireNonNegative(timeoutMs, "readTimeoutMs")
            return this
        }

        fun writeTimeoutMs(timeoutMs: Long): Builder {
            this.writeTimeoutMs = requireNonNegative(timeoutMs, "writeTimeoutMs")
            return this
        }

        fun callTimeoutMs(timeoutMs: Long): Builder {
            this.callTimeoutMs = requireNonNegative(timeoutMs, "callTimeoutMs")
            return this
        }

        private fun requireNonNegative(value: Long, name: String): Long {
            require(value >= 0L) { "$name 不能为负数: $value" }
            return value
        }

        /** 供声明式入口（Hilt / App Startup）判断是否具备可构建配置，避免无配置时抛异常打断启动。 */
        fun hasBaseUrl(): Boolean = apiUrl != null || baseUrl != null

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
                printHttpLogLevel = printHttpLogLevel
                    ?: if (isDebug) RequestInterceptor.Level.ALL else RequestInterceptor.Level.NONE,
                formatPrinter = formatPrinter,
                cacheFile = cacheFile,
                dataBase = dataBase,
                imageLoaderInterceptor = imageLoaderInterceptor,
                isDebug = isDebug,
                cryptoProvider = cryptoProvider,
                errorMapper = errorMapper,
                errorDisplayStrategy = errorDisplayStrategy,
                connectTimeoutMs = connectTimeoutMs,
                readTimeoutMs = readTimeoutMs,
                writeTimeoutMs = writeTimeoutMs,
                callTimeoutMs = callTimeoutMs
            )
        }
    }

    companion object {

        const val DEFAULT_CONNECT_TIMEOUT_MS: Long = 10_000L
        const val DEFAULT_READ_TIMEOUT_MS: Long = 10_000L
        const val DEFAULT_WRITE_TIMEOUT_MS: Long = 10_000L
        const val DEFAULT_CALL_TIMEOUT_MS: Long = 30_000L

        @Volatile
        private var installed: FoundationConfig? = null

        /**
         * KV 后端开关（3.0.0-alpha04 合并自 storage.FoundationConfig）。
         * 保持进程级可切换（线上异常时一行回滚 LEGACY_SP_ONLY），旧包名对象委托到此处。
         */
        @JvmStatic
        @Volatile
        var kvBackend: KvBackend = KvBackend.MMKV_DUAL_WRITE

        /** 是否允许首次把旧 SP 数据导入 MMKV（默认开启）。 */
        @JvmStatic
        @Volatile
        var migrateFromSp: Boolean = true

        /**
         * KV 多进程模式开关（3.0.0-alpha06，默认 false）。
         * false = MMKV.SINGLE_PROCESS_MODE（与历史版本完全一致，零割裂）；
         * 多进程宿主可置 true 切换为 MMKV.MULTI_PROCESS_MODE（须在首次访问 KV 前设置）。
         */
        @JvmStatic
        @Volatile
        var kvMultiProcess: Boolean = false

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

        /** 仅供单测隔离：清空已安装配置与存储开关。 */
        @JvmStatic
        fun resetForTest() {
            installed = null
            kvBackend = KvBackend.MMKV_DUAL_WRITE
            migrateFromSp = true
            kvMultiProcess = false
        }
    }
}
