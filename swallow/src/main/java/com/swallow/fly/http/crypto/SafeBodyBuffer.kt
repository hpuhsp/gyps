package com.swallow.fly.http.crypto

import okhttp3.Response
import okio.BufferedSource
import java.nio.charset.Charset

/**
 * 有界响应体窥视工具（安全缓冲边界，3.0.0-alpha03）。
 *
 * 背景：旧 `RequestInterceptor` 用 `source.request(Long.MAX_VALUE)` 把整个响应体读进内存
 * 再手动解 gzip/zlib（`arch-review-eva-best-practices.md` P0-3/F-C1），大响应会 OOM，
 * 且 OkHttp 的 `BridgeInterceptor` 已透明处理 gzip，应用层再解压属冗余。
 *
 * 本工具只做两件事：
 * 1. **有界**：最多读取 `maxBytes`（默认 1 MB）到内存，超出只返回截断文本 + `truncated = true`；
 * 2. **不消费**：只填充/克隆 Okio 缓冲，不 `readString` 原始 body，调用方后续仍可完整读取响应。
 */
object SafeBodyBuffer {

    const val DEFAULT_MAX_BYTES: Long = 1024L * 1024L

    data class Peek(
        val text: String,
        val bytesRead: Long,
        val truncated: Boolean,
        val totalBytesInBuffer: Long
    )

    /**
     * 窥视 [response] 的 body（不会消费它）。body 为空时返回 null。
     */
    @JvmStatic
    @JvmOverloads
    fun peek(
        response: Response,
        maxBytes: Long = DEFAULT_MAX_BYTES,
        charset: Charset? = null
    ): Peek? {
        val body = response.body ?: return null
        val limited = maxBytes.coerceAtLeast(0L)
        val source = body.source()
        // 多要 1 字节用于判断是否被截断；读取量上界 = limited + 1
        source.request(limited + 1L)
        val cs = charset
            ?: body.contentType()?.charset(Charset.forName("UTF-8"))
            ?: Charset.forName("UTF-8")
        return peek(source, limited, cs)
    }

    /**
     * 直接窥视一个 Okio [BufferedSource]（调用方需先 `request(...)` 填充到期望大小）。
     */
    @JvmStatic
    fun peek(source: BufferedSource, maxBytes: Long, charset: Charset): Peek {
        val limited = maxBytes.coerceAtLeast(0L)
        val buffer = source.buffer()
        val total = buffer.size
        val bytesRead = minOf(total, limited)
        val clone = buffer.clone()
        val bytes = clone.readByteArray(bytesRead)
        return Peek(
            text = String(bytes, charset),
            bytesRead = bytesRead,
            truncated = total > limited,
            totalBytesInBuffer = total
        )
    }
}
