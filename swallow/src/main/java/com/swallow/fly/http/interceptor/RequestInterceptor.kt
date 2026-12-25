package com.swallow.fly.http.interceptor

import androidx.annotation.Nullable
import com.swallow.fly.http.printer.CharacterHandler
import com.swallow.fly.http.printer.FormatPrinter
import com.swallow.fly.http.crypto.SafeBodyBuffer
import com.swallow.fly.utils.UrlEncoderUtils
import okhttp3.*
import okio.Buffer
import okio.Sink
import okio.Timeout
import okio.buffer
import timber.log.Timber
import java.io.IOException
import java.io.UnsupportedEncodingException
import java.net.URLDecoder
import java.nio.charset.Charset
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * @Description:
 * @Author:   Hsp
 * @Email:    1101121039@qq.com
 * @CreateTime:     2020/8/29 14:36
 * @UpdateRemark:   更新说明：
 */
@Singleton
class RequestInterceptor @Inject constructor(
    handler: GlobalHttpHandler?,
    printer: FormatPrinter?,
    level: Level
) : Interceptor {

    /**
     * 兼容字段（3.0.0-alpha05）：保留公开 @JvmField 字段以维持 ABI；
     * Hilt 已改为构造注入（见主构造器），不再对字段做注入。
     */
    @JvmField
    @Nullable
    var mHandler: GlobalHttpHandler? = handler

    @JvmField
    @Nullable
    var mPrinter: FormatPrinter? = printer

    @JvmField
    var printLevel: Level = level

    /** 兼容旧的无参构造（3.0.0-alpha05 起 Hilt 走主构造注入）。 */
    constructor() : this(null, null, Level.ALL)

    enum class Level {
        /**
         * 不打印log
         */
        NONE,

        /**
         * 只打印请求信息
         */
        REQUEST,

        /**
         * 只打印响应信息
         */
        RESPONSE,

        /**
         * 所有数据全部打印
         */
        ALL
    }

    @Throws(IOException::class)
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        // 3.0.0-alpha05（P1）：截取局部快照，消除 `!!` 强解包并保证同一请求内配置一致
        val handler = mHandler
        val printer = mPrinter
        val level = printLevel
        val logRequest =
            level == Level.ALL || level != Level.NONE && level == Level.REQUEST
        if (logRequest) {
            //打印请求信息
            val requestBody = request.body
            if (requestBody != null && isParseable(requestBody.contentType())) {
                printer?.printJsonRequest(request, parseParams(request))
            } else {
                printer?.printFileRequest(request)
            }
        }
        val logResponse =
            level == Level.ALL || level != Level.NONE && level == Level.RESPONSE
        val t1 = if (logResponse) System.nanoTime() else 0
        val originalResponse: Response
        originalResponse = try {
            chain.proceed(request)
        } catch (e: Exception) {
            val response = handler?.redirectRequest(chain, request, e)
            if (null != response) {
                return response
            } else {
                Timber.w("Http Error: $e")
                throw e
            }
        }
        val t2 = if (logResponse) System.nanoTime() else 0
        val responseBody = originalResponse.body

        //打印响应结果
        var bodyString: String? = null
        if ((logResponse || handler != null) &&
            responseBody != null && isParseable(responseBody.contentType())
        ) {
            bodyString = printResult(request, originalResponse, logResponse)
        }
        if (logResponse) {
            val segmentList =
                request.url.encodedPathSegments
            val header = originalResponse.headers.toString()
            val code = originalResponse.code
            val isSuccessful = originalResponse.isSuccessful
            val message = originalResponse.message
            val url = originalResponse.request.url.toString()
            if (responseBody != null && isParseable(responseBody.contentType())) {
                printer?.printJsonResponse(
                    TimeUnit.NANOSECONDS.toMillis(t2 - t1), isSuccessful,
                    code, header, responseBody.contentType(), bodyString, segmentList, message, url
                )
            } else {
                printer?.printFileResponse(
                    TimeUnit.NANOSECONDS.toMillis(t2 - t1),
                    isSuccessful, code, header, segmentList, message, url
                )
            }
        }
        return handler?.onHttpResultResponse(
            bodyString,
            chain,
            originalResponse
        ) ?: originalResponse
    }

    /**
     * 读取响应结果文本（有界窥视，3.0.0-alpha03）。
     *
     * - 不再全量读取响应体入内存（旧实现 request(Long.MAX_VALUE)），最多读取 [MAX_LOG_BODY_BYTES]（默认 256 KB）；
     * - 不再手工 gzip/zlib 解压：OkHttp 的 `BridgeInterceptor` 已透明解压，`Content-Encoding` 层
     *   在应用拦截器看到时通常是已解码明文（旧实现的二次解压属冗余且易触发边界错误）；
     * - 只 peek 不消费原始 body，调用方（含 `GlobalHttpHandler`）仍可完整读取响应。
     * - 仅在 `logResponse || handler != null` 时才会调用并 peek（最多 [MAX_LOG_BODY_BYTES] 256KB）。
     *
     * @return 截断后的响应文本；不可解析或读取失败返回空串/错误串（与旧行为一致，不抛）。
     */
    @Nullable
    @Throws(IOException::class)
    private fun printResult(
        request: Request,
        response: Response,
        logResponse: Boolean
    ): String? {
        return try {
            val peek = SafeBodyBuffer.peek(response, MAX_LOG_BODY_BYTES)
            peek?.text ?: ""
        } catch (e: IOException) {
            Timber.w(e, "RequestInterceptor printResult 失败")
            "{\"error\": \"" + e.message + "\"}"
        }
    }

    /**
     * 解析请求服务器的请求参数
     *
     * @param request [Request]
     * @return 解析后的请求信息
     * @throws UnsupportedEncodingException
     */
    @Throws(UnsupportedEncodingException::class)
    fun parseParams(request: Request): String {
        return try {
            val body = request.body ?: return ""
            // one-shot 请求体只能写一次，日志嗅探会消费它，必须跳过解析
            if (body.isOneShot()) return ""
            var charset = Charset.forName("UTF-8")
            val contentType = body.contentType()
            if (contentType != null) {
                charset = contentType.charset(charset)
            }
            // 3.0.0-alpha06：请求体日志有界缓冲（最多 MAX_LOG_BODY_BYTES），防止大请求体全量入内存
            val boundedBuffer = Buffer()
            var captured = 0L
            val captureSink = object : Sink {
                override fun write(source: Buffer, byteCount: Long) {
                    val budget = (MAX_LOG_BODY_BYTES - captured).coerceAtLeast(0L)
                    val toCapture = minOf(byteCount, budget)
                    if (toCapture > 0L) {
                        boundedBuffer.write(source, toCapture)
                        captured += toCapture
                    }
                    val toSkip = byteCount - toCapture
                    if (toSkip > 0L) source.skip(toSkip)
                }

                override fun flush() = Unit

                override fun timeout(): Timeout = Timeout.NONE

                override fun close() = Unit
            }
            val sink = captureSink.buffer()
            body.writeTo(sink)
            sink.flush()
            var json: String = boundedBuffer.readString(charset)
            if (isForm(contentType) && UrlEncoderUtils.hasUrlEncoded(json)) {
                json = URLDecoder.decode(json, convertCharset(charset))
            }
            CharacterHandler.jsonFormat(json) ?: ""
        } catch (e: IOException) {
            Timber.w(e, "RequestInterceptor parseParams 失败")
            "{\"error\": \"" + e.message + "\"}"
        }
    }

    companion object {

        /** 日志/窥视响应体的最大字节数（默认 256 KB）：避免大响应全量入内存（Moon F-C1 / Eva P0-3）。 */
        const val MAX_LOG_BODY_BYTES: Long = 256L * 1024L

        /**
         * 是否可以解析
         *
         * @param mediaType [MediaType]
         * @return `true` 为可以解析
         */
        fun isParseable(mediaType: MediaType?): Boolean {
            return if (mediaType?.type == null) false else isText(mediaType) || isPlain(
                mediaType
            )
                    || isJson(mediaType) || isForm(mediaType)
                    || isHtml(mediaType) || isXml(mediaType)
        }

        fun isText(mediaType: MediaType?): Boolean {
            return if (mediaType?.type == null) false else mediaType.type == "text"
        }

        fun isPlain(mediaType: MediaType?): Boolean {
            return if (mediaType?.subtype == null) false else mediaType.subtype.lowercase()
                .contains("plain")
        }

        fun isJson(mediaType: MediaType?): Boolean {
            return if (mediaType?.subtype == null) false else mediaType.subtype.lowercase()
                .contains("json")
        }

        fun isXml(mediaType: MediaType?): Boolean {
            return if (mediaType?.subtype == null) false else mediaType.subtype.lowercase()
                .contains("xml")
        }

        fun isHtml(mediaType: MediaType?): Boolean {
            return if (mediaType?.subtype == null) false else mediaType.subtype.lowercase()
                .contains("html")
        }

        fun isForm(mediaType: MediaType?): Boolean {
            return if (mediaType?.subtype == null) false else mediaType.subtype.lowercase()
                .contains("x-www-form-urlencoded")
        }

        fun convertCharset(charset: Charset?): String {
            val s = charset.toString()
            val i = s.indexOf("[")
            return if (i == -1) s else s.substring(i + 1, s.length - 1)
        }
    }
}
