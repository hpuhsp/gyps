package com.swallow.fly.contract

import com.google.gson.JsonSyntaxException
import com.swallow.fly.http.ResponseErrorListenerImpl
import com.swallow.fly.http.error.DefaultErrorMapper
import com.swallow.fly.http.error.ErrorDisplayStrategy
import com.swallow.fly.http.error.HttpError
import com.swallow.fly.http.error.NoOpErrorDisplayStrategy
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * P0/P1 契约测试（3.0.0-alpha03）：错误映射（纯函数）+ 展示策略解耦（网络层不再直接弹 Toast）。
 */
class ErrorMapperTest {

    private val mapper = DefaultErrorMapper()

    @Test
    fun `未知异常与 null 映射为未知错误`() {
        val nullError = mapper.map(null)
        assertEquals(HttpError.CODE_UNKNOWN, nullError.code)
        assertEquals("未知错误", nullError.message)
        assertNull(nullError.cause)

        val other = IllegalStateException("boom")
        val mapped = mapper.map(other)
        assertEquals(HttpError.CODE_UNKNOWN, mapped.code)
        assertEquals("boom", mapped.message)
        assertSame(other, mapped.cause)
    }

    @Test
    fun `常见网络异常映射文案保持原样`() {
        assertEquals("网络不可用", mapper.map(UnknownHostException("x")).message)
        assertEquals(HttpError.CODE_NETWORK_UNAVAILABLE, mapper.map(UnknownHostException("x")).code)

        assertEquals("请求网络超时", mapper.map(SocketTimeoutException("x")).message)
        assertEquals(HttpError.CODE_TIMEOUT, mapper.map(SocketTimeoutException("x")).code)

        assertEquals("连接服务器失败，请检查网络~", mapper.map(ConnectException("x")).message)
        assertEquals(HttpError.CODE_CONNECT_FAILED, mapper.map(ConnectException("x")).code)

        assertEquals("数据解析错误", mapper.map(JsonSyntaxException("x")).message)
        assertEquals(HttpError.CODE_PARSE_ERROR, mapper.map(JsonSyntaxException("x")).code)
    }

    @Test
    fun `HttpException 按状态码映射`() {
        val notFound = HttpException(
            Response.error<String>(404, "".toResponseBody("text/plain".toMediaType()))
        )
        val mapped = mapper.map(notFound)
        assertEquals(404, mapped.code)
        assertEquals("请求地址不存在", mapped.message)

        val serverError = HttpException(
            Response.error<String>(500, "".toResponseBody("text/plain".toMediaType()))
        )
        assertEquals("服务器发生错误", mapper.map(serverError).message)
    }

    @Test
    fun `ResponseErrorListenerImpl 走注入策略且返回原异常`() {
        val captured = ArrayList<HttpError>()
        val display = ErrorDisplayStrategy { captured.add(it) }
        val listener = ResponseErrorListenerImpl(mapper, display)

        val cause = UnknownHostException("离线")
        val returned = listener.handleResponseError(cause)

        assertSame("handleResponseError 必须返回原异常（保持 ErrorHandler seam 语义）", cause, returned)
        assertEquals(1, captured.size)
        assertEquals("网络不可用", captured[0].message)
    }

    @Test
    fun `默认策略 NoOp 不产生任何副作用`() {
        val listener = ResponseErrorListenerImpl(mapper, NoOpErrorDisplayStrategy)
        val cause = SocketTimeoutException("timeout")
        assertSame(cause, listener.handleResponseError(cause))
        // null 也不应抛异常
        assertNull(listener.handleResponseError(null))
    }

    @Test
    fun `网络层源码不得再直接依赖 Toast 工具`() {
        val impl = java.io.File("src/main/java/com/swallow/fly/http/ResponseErrorListenerImpl.kt").readText()
        assertTrue("ResponseErrorListenerImpl 不应直接调用 FastUtils.makeText", !impl.contains("FastUtils.makeText"))
        val mapperSrc = java.io.File("src/main/java/com/swallow/fly/http/error/DefaultErrorMapper.kt").readText()
        assertTrue("ErrorMapper 实现不得包含 UI/Timber 副作用", !mapperSrc.contains("Timber") && !mapperSrc.contains("FastUtils"))
    }
}
