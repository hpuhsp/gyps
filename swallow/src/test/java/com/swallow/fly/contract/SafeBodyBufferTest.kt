package com.swallow.fly.contract

import com.swallow.fly.http.crypto.SafeBodyBuffer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P0/P1 契约测试（3.0.0-alpha03）：有界响应体窥视（不 OOM、不消费原始 body）。
 */
class SafeBodyBufferTest {

    private fun response(body: String): Response = Response.Builder()
        .request(Request.Builder().url("https://example.invalid/api").build())
        .protocol(Protocol.HTTP_1_1)
        .code(200)
        .message("OK")
        .body(body.toResponseBody("application/json; charset=utf-8".toMediaType()))
        .build()

    @Test
    fun `小响应体完整返回且不被消费`() {
        val original = """{"code":0,"message":"ok"}"""
        val resp = response(original)

        val peek = SafeBodyBuffer.peek(resp, maxBytes = 1024)

        assertNotNull(peek)
        assertEquals(original, peek!!.text)
        assertEquals(original.toByteArray(Charsets.UTF_8).size.toLong(), peek.bytesRead)
        assertFalse(peek.truncated)
        // 关键：窥视后原始 body 仍可完整读取
        assertEquals(original, resp.body!!.string())
    }

    @Test
    fun `超过上限的响应体被截断且读取量有上界`() {
        val original = "x".repeat(4096)
        val resp = response(original)

        val peek = SafeBodyBuffer.peek(resp, maxBytes = 100)

        assertNotNull(peek)
        assertTrue(peek!!.truncated)
        assertEquals(100L, peek.bytesRead)
        assertEquals("x".repeat(100), peek.text)
        // 原始 body 仍完整可读
        assertEquals(original, resp.body!!.string())
    }

    @Test
    fun `响应体为空时返回 null`() {
        val resp = Response.Builder()
            .request(Request.Builder().url("https://example.invalid/api").build())
            .protocol(Protocol.HTTP_1_1)
            .code(204)
            .message("No Content")
            .body(null)
            .build()
        assertNull(SafeBodyBuffer.peek(resp))
    }

    @Test
    fun `RequestInterceptor 不再全量缓冲或手工解压`() {
        val src = java.io.File("src/main/java/com/swallow/fly/http/interceptor/RequestInterceptor.kt").readText()
        assertFalse("禁止 source.request(Long.MAX_VALUE) 全量入内存", src.contains("source.request(Long.MAX_VALUE)"))
        assertFalse("禁止手工 gzip/zlib 解压", src.contains("ZipHelper"))
        assertTrue("日志读取必须走 SafeBodyBuffer", src.contains("SafeBodyBuffer.peek"))
        assertTrue("必须设置日志窥视上限", src.contains("MAX_LOG_BODY_BYTES"))
    }
}
