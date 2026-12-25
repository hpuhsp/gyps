package com.swallow.fly.contract

import com.swallow.fly.base.app.config.FoundationConfig
import com.swallow.fly.base.app.config.GlobalConfigModule
import com.swallow.fly.http.ResponseErrorListener
import com.swallow.fly.http.ResponseErrorListenerImpl
import com.swallow.fly.http.TimeoutCallAdapterFactory
import com.swallow.fly.http.error.DefaultErrorMapper
import com.swallow.fly.http.error.ErrorDisplayStrategy
import com.swallow.fly.http.error.ErrorMapper
import com.swallow.fly.http.error.HttpError
import com.swallow.fly.http.interceptor.RequestInterceptor
import com.swallow.fly.http.printer.CharacterHandler
import com.swallow.fly.http.printer.DefaultFormatPrinter
import com.swallow.fly.utils.FastUtils
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.BufferedSink
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Retrofit
import java.io.EOFException
import java.io.File
import java.net.UnknownHostException
import java.text.ParseException as JavaTextParseException
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException

/**
 * Wave 12（gyps 3.0.0-alpha12）底座 P0/P1 修复与防回归契约测试：
 * 1) GlobalConfigModule 默认错误监听不再回退 no-op，而是委托配置的 ErrorMapper + ErrorDisplayStrategy；
 * 2) CharacterHandler / FastUtils 去掉 okhttp3.internal.and，使用纯 Kotlin 位运算；
 * 3) printHttpLogLevel 默认随 isDebug 联动、显式覆盖优先；日志统一 Timber；
 * 4) TimeoutCallAdapterFactory / DefaultErrorMapper / RequestInterceptor / DefaultFormatPrinter 健壮性守卫；
 * 5) imageLoaderInterceptor 归属边界（dream-whale 不内置全局 AppGlideModule）；
 * 6) 版本号 3.0.0-alpha12 与手册/守卫/兼容文档同步。
 */
class Wave12CoreFixesContractTest {

    @After
    fun tearDown() {
        FoundationConfig.resetForTest()
    }

    private fun source(path: String): String = File(path).readText()

    @Test
    fun `默认响应错误监听器委托 ErrorMapper 与 ErrorDisplayStrategy 而非 no-op`() {
        val displayed = ArrayList<HttpError>()
        val mapper = ErrorMapper { cause ->
            HttpError(777, "mapped:${cause?.message}", cause)
        }
        val display = ErrorDisplayStrategy { error -> displayed.add(error) }
        FoundationConfig.install(
            FoundationConfig.builder()
                .baseurl("https://example.invalid/")
                .errorMapper(mapper)
                .errorDisplayStrategy(display)
                .build()
        )

        val listener = GlobalConfigModule.provideResponseErrorListener()
        assertTrue("默认注入必须为 ResponseErrorListenerImpl", listener is ResponseErrorListenerImpl)
        val cause = UnknownHostException("offline")
        val returned = listener.handleResponseError(cause)
        assertSame("handleResponseError 必须返回原异常", cause, returned)
        assertEquals("ErrorMapper 必须被调用", 1, displayed.size)
        assertEquals("mapped:offline", displayed[0].message)

        val explicit = object : ResponseErrorListener {
            override fun handleResponseError(t: Throwable?): Throwable? = t
        }
        FoundationConfig.install(
            FoundationConfig.builder()
                .baseurl("https://example.invalid/")
                .responseErrorListener(explicit)
                .build()
        )
        assertSame("显式 errorListener 必须优先", explicit, GlobalConfigModule.provideResponseErrorListener())

        val moduleSrc = source("src/main/java/com/swallow/fly/base/app/config/GlobalConfigModule.kt")
        assertFalse("不得回退 no-op IDENTITY_ERROR_LISTENER", moduleSrc.contains("IDENTITY_ERROR_LISTENER"))
        assertTrue(moduleSrc.contains("ResponseErrorListenerImpl("))
        assertTrue(moduleSrc.contains("config.errorMapper"))
        assertTrue(moduleSrc.contains("config.errorDisplayStrategy"))
    }

    @Test
    fun `CharacterHandler 与 FastUtils 使用纯 Kotlin 位运算且无 okhttp internal import`() {
        val characterSrc = source("src/main/java/com/swallow/fly/http/printer/CharacterHandler.kt")
        val fastUtilsSrc = source("src/main/java/com/swallow/fly/utils/FastUtils.kt")
        assertFalse(characterSrc.contains("okhttp3.internal"))
        assertFalse(fastUtilsSrc.contains("okhttp3.internal"))
        assertEquals("6141", CharacterHandler.str2HexStr("aA"))
        assertEquals("900150983cd24fb0d6963f7d28e17f72", FastUtils.encodeToMD5("abc"))
    }

    @Test
    fun `consumer-rules 无已移除的 okhttp internal and 且仅保留经审计的 OkHttp5 规则`() {
        val rules = File("consumer-rules.pro").readText()
        assertFalse(rules.contains("okhttp3.internal.and"))
        val refs = Regex("okhttp3\\.internal\\.[A-Za-z0-9_.]+")
            .findAll(rules)
            .map { it.value }
            .toSet()
        val audited = setOf(
            "okhttp3.internal.publicsuffix.PublicSuffixDatabase",
            "okhttp3.internal.platform.ConscryptPlatform"
        )
        assertTrue("consumer-rules 出现未经审计的 okhttp3.internal 引用：$refs", audited.containsAll(refs))
        assertTrue(rules.contains("okhttp3.internal.publicsuffix.PublicSuffixDatabase"))
        assertTrue(rules.contains("okhttp3.internal.platform.ConscryptPlatform"))
    }

    @Test
    fun `printHttpLogLevel 未显式指定时随 isDebug 联动且显式覆盖优先`() {
        val defaultCfg = FoundationConfig.builder()
            .baseurl("https://example.invalid/")
            .build()
        assertFalse(defaultCfg.isDebug)
        assertEquals(RequestInterceptor.Level.NONE, defaultCfg.printHttpLogLevel)

        val debugCfg = FoundationConfig.builder()
            .baseurl("https://example.invalid/")
            .isDebug(true)
            .build()
        assertEquals(RequestInterceptor.Level.ALL, debugCfg.printHttpLogLevel)

        val explicitRequest = FoundationConfig.builder()
            .baseurl("https://example.invalid/")
            .isDebug(false)
            .printHttpLogLevel(RequestInterceptor.Level.REQUEST)
            .build()
        assertEquals(RequestInterceptor.Level.REQUEST, explicitRequest.printHttpLogLevel)

        val explicitNone = FoundationConfig.builder()
            .baseurl("https://example.invalid/")
            .isDebug(true)
            .printHttpLogLevel(RequestInterceptor.Level.NONE)
            .build()
        assertEquals(RequestInterceptor.Level.NONE, explicitNone.printHttpLogLevel)

        val orderIndependent = FoundationConfig.builder()
            .baseurl("https://example.invalid/")
            .printHttpLogLevel(RequestInterceptor.Level.RESPONSE)
            .isDebug(false)
            .build()
        assertEquals(RequestInterceptor.Level.RESPONSE, orderIndependent.printHttpLogLevel)

        FoundationConfig.install(debugCfg)
        assertEquals(RequestInterceptor.Level.ALL, GlobalConfigModule.providePrintHttpLogLevel())
    }

    @Test
    fun `DefaultFormatPrinter 统一走 Timber 且守卫空行与 XML 安全处理`() {
        val printerSrc = source("src/main/java/com/swallow/fly/http/printer/DefaultFormatPrinter.kt")
        assertFalse("DefaultFormatPrinter 不得直接依赖 android.util.Log", printerSrc.contains("android.util.Log"))
        assertFalse("DefaultFormatPrinter 不得直接调用 Log.d", Regex("\\bLog\\.d\\(").containsMatchIn(printerSrc))
        assertTrue("DefaultFormatPrinter 必须统一走 Timber.tag", printerSrc.contains("Timber.tag("))
        assertTrue("logLines 必须守卫 lineLength == 0", printerSrc.contains("lineLength == 0"))

        // 空行在旧实现会触发 除零异常，此处验证已不再抛异常
        DefaultFormatPrinter.logLines("Wave12", arrayOf("", "abc"), false)

        val characterSrc = source("src/main/java/com/swallow/fly/http/printer/CharacterHandler.kt")
        assertTrue(characterSrc.contains("XMLConstants.FEATURE_SECURE_PROCESSING"))
        assertTrue(characterSrc.contains("setFeature("))
    }

    @Test
    fun `BaseApplication 与 LoggerExt 默认日志级别跟随 FoundationConfig 且示例 app 已同步`() {
        val baseAppSrc = source("src/main/java/com/swallow/fly/base/BaseApplication.kt")
        assertTrue(baseAppSrc.contains("initLogger(FoundationConfig.isDebugEnabled())"))
        val loggerExtSrc = source("src/main/java/com/swallow/fly/ext/LoggerExt.kt")
        assertTrue(loggerExtSrc.contains("fun Application.initLogger(isDebug: Boolean = false)"))

        val sampleApp = File("../app/src/main/java/com/swallow/gyps/MyApplication.kt").readText()
        assertTrue(sampleApp.contains("initLogger(BuildConfig.DEBUG)"))
        val sampleCfg = File("../app/src/main/java/com/swallow/gyps/app/GlobalConfiguration.kt").readText()
        assertTrue(sampleCfg.contains("isDebug(BuildConfig.DEBUG)"))
    }

    @Test
    fun `TimeoutCallAdapterFactory 先判返回类型再调用 nextCallAdapter 且 adapt 委托 delegate`() {
        val src = source("src/main/java/com/swallow/fly/http/TimeoutCallAdapterFactory.kt")
        val rawTypeCheck = src.indexOf("if (getRawType(returnType) != Call::class.java)")
        val nextCallAdapter = src.indexOf("retrofit.nextCallAdapter(")
        assertTrue("必须先判断 returnType 是否为 Call", rawTypeCheck >= 0)
        assertTrue("nextCallAdapter 必须在 returnType 判断之后调用", nextCallAdapter > rawTypeCheck)
        assertTrue("adapt 必须委托 delegate.adapt(call)", src.contains(".adapt(call)"))

        val retrofit = Retrofit.Builder().baseUrl("https://example.invalid/").build()
        assertNull(
            "非 Call 返回类型必须直接返回 null，不能触发 nextCallAdapter 异常",
            TimeoutCallAdapterFactory.create().get(String::class.java, emptyArray<Annotation>(), retrofit)
        )
    }

    @Test
    fun `DefaultErrorMapper 覆盖 SSL EOF 文本解析异常与 HTTP2 空 message 兜底`() {
        val mapper = DefaultErrorMapper()

        val handshake = mapper.map(SSLHandshakeException("hs"))
        assertEquals(HttpError.CODE_CONNECT_FAILED, handshake.code)
        assertTrue(handshake.message.contains("安全连接失败"))
        assertNotNull(handshake.cause)

        val ssl = mapper.map(SSLException("ssl"))
        assertEquals(HttpError.CODE_CONNECT_FAILED, ssl.code)
        assertTrue(ssl.message.contains("安全连接失败"))

        val eof = mapper.map(EOFException("eof"))
        assertEquals(HttpError.CODE_CONNECT_FAILED, eof.code)
        assertTrue(eof.message.contains("连接已断开"))

        val parse = mapper.map(JavaTextParseException("bad", 0))
        assertEquals(HttpError.CODE_PARSE_ERROR, parse.code)
        assertEquals("数据解析错误", parse.message)

        val http2Raw = Response.Builder()
            .request(Request.Builder().url("https://example.invalid/").build())
            .protocol(Protocol.HTTP_2)
            .code(503)
            .message("")
            .build()
        val http2 = HttpException(
            retrofit2.Response.error<Any>(
                "".toResponseBody("text/plain".toMediaType()),
                http2Raw
            )
        )
        val mapped = mapper.map(http2)
        assertEquals(503, mapped.code)
        assertEquals("服务器返回错误(503)", mapped.message)
    }

    @Test
    fun `RequestInterceptor 守卫 peek 条件 oneShot 请求体与仅表单 URL 解码`() {
        val src = source("src/main/java/com/swallow/fly/http/interceptor/RequestInterceptor.kt")
        assertTrue("printResult 仅在 logResponse 或 handler 存在时调用", src.contains("(logResponse || handler != null)"))
        assertTrue("parseParams 必须跳过 oneShot 请求体", src.contains("body.isOneShot()"))
        assertTrue(
            "URLDecoder.decode 仅在 isForm(contentType) 时执行",
            src.contains("isForm(contentType) && UrlEncoderUtils.hasUrlEncoded(json)")
        )

        val oneShotBody = object : RequestBody() {
            override fun contentType() = "application/json".toMediaType()
            override fun isOneShot(): Boolean = true
            override fun writeTo(sink: BufferedSink) {
                sink.writeUtf8("{\"a\":1}")
            }
        }
        val oneShotRequest = Request.Builder()
            .url("https://example.invalid/")
            .post(oneShotBody)
            .build()
        assertEquals("", RequestInterceptor().parseParams(oneShotRequest))

        val formRequest = Request.Builder()
            .url("https://example.invalid/")
            .post(FormBody.Builder().add("name", "中文").build())
            .build()
        assertEquals("name=中文", RequestInterceptor().parseParams(formRequest))

        val jsonRequest = Request.Builder()
            .url("https://example.invalid/")
            .post("{\"x\":\"%E4%B8%AD\"}".toRequestBody("application/json".toMediaType()))
            .build()
        val parsedJson = RequestInterceptor().parseParams(jsonRequest)
        assertTrue("JSON 请求体不得执行 URLDecoder.decode：$parsedJson", parsedJson.contains("%E4%B8%AD"))
        assertFalse(parsedJson.contains("中"))
    }

    @Test
    fun `dream-whale 不内置全局 AppGlideModule 且 KDoc 与手册说明 imageLoaderInterceptor 归属`() {
        val cfgSrc = source("src/main/java/com/swallow/fly/base/app/config/FoundationConfig.kt")
        assertTrue("FoundationConfig KDoc 需说明 AppGlideModule 归属", cfgSrc.contains("AppGlideModule"))
        assertTrue("FoundationConfig KDoc 需提及 FlyGlideModule", cfgSrc.contains("FlyGlideModule"))
        assertTrue("FoundationConfig KDoc 需说明不提供 LibraryGlideModule", cfgSrc.contains("LibraryGlideModule"))
        assertTrue("FoundationConfig KDoc 需给出 4.0 统一建议", cfgSrc.contains("4.0"))

        var appGlideModuleFiles = 0
        File("src/main").walkTopDown()
            .filter { it.isFile && (it.extension == "kt" || it.extension == "java") }
            .forEach { file ->
                val text = file.readText()
                if (text.contains("import com.bumptech.glide.annotation.GlideModule") ||
                    Regex(""":\s*AppGlideModule\s*\(\)""").containsMatchIn(text)
                ) {
                    appGlideModuleFiles++
                }
            }
        assertEquals("dream-whale 主源码不得内置全局 AppGlideModule", 0, appGlideModuleFiles)
        assertNotNull(GlobalConfigModule::class.java.getMethod("provideImageLoaderInterceptor"))

        val handbook = File("../docs/AI_AGENT_3X_TO_4X_HANDBOOK.md").readText()
        assertTrue(handbook.contains("imageLoaderInterceptor"))
        assertTrue(handbook.contains("AppGlideModule"))
    }

    @Test
    fun `Wave12 版本号与模块清单同步 3_0_0-alpha12`() {
        val props = File("../gradle.properties").readText()
        assertTrue(props.contains("VERSION_NAME=3.0.0-alpha12"))
        val manifest = File("../module-manifest.json").readText()
        assertTrue(manifest.contains("\"version\": \"3.0.0-alpha12\""))
        assertTrue(manifest.contains("\"branch\": \"develop\""))
        val bom = File("../foundation-bom/build.gradle").readText()
        assertTrue(bom.contains("io.github.hpuhsp:dream-whale:3.0.0-alpha12"))
        assertTrue(bom.contains("io.github.hpuhsp:foundation-contracts:3.0.0-alpha12"))
        assertTrue(bom.contains("io.github.hpuhsp:foundation-legacy-compat:3.0.0-alpha12"))
        val marker = File("../foundation-legacy-compat/src/main/java/com/swallow/fly/legacy/compat/LegacyCompatMarker.kt").readText()
        assertTrue(marker.contains("const val VERSION: String = \"3.0.0-alpha12\""))
    }

    @Test
    fun `手册 守卫规则 与 API 兼容文档记录 Wave12 契约`() {
        val handbook = File("../docs/AI_AGENT_3X_TO_4X_HANDBOOK.md").readText()
        listOf(
            ".responseErrorListener(ResponseErrorListenerImpl(context))",
            "printHttpLogLevel",
            "imageLoaderInterceptor",
            "3.0.0-alpha12",
            "AppGlideModule"
        ).forEach { assertTrue("handbook 缺少：$it", handbook.contains(it)) }

        val guardrail = File("../docs/GUARDRAIL_RULES_3X.md").readText()
        listOf(
            "3.0.0-alpha12",
            "Wave12CoreFixesContractTest",
            "responseErrorListener",
            "printHttpLogLevel",
            "imageLoaderInterceptor",
            "AppGlideModule"
        ).forEach { assertTrue("guardrail 缺少：$it", guardrail.contains(it)) }

        val api = File("../API_COMPATIBILITY.md").readText()
        listOf(
            "3.0.0-alpha12",
            "responseErrorListener",
            "printHttpLogLevel",
            "imageLoaderInterceptor",
            "Wave12CoreFixesContractTest"
        ).forEach { assertTrue("API_COMPATIBILITY 缺少：$it", api.contains(it)) }
    }
}
