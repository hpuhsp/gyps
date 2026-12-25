package com.swallow.fly.http.error

import android.net.ParseException
import com.google.gson.JsonIOException
import com.google.gson.JsonParseException
import org.json.JSONException
import retrofit2.HttpException
import java.io.EOFException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.text.ParseException as JavaTextParseException
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException

/**
 * 默认错误映射（Strategy 的默认实现）：纯函数、无 Context、无 UI 副作用。
 *
 * 文案与原 `ResponseErrorListenerImpl` 保持一致，保证用户可见提示不回归；
 * 只把「映射」从「展示（Toast）」中剥离出来。
 */
class DefaultErrorMapper : ErrorMapper {

    override fun map(cause: Throwable?): HttpError {
        if (cause == null) {
            return HttpError(HttpError.CODE_UNKNOWN, "未知错误", null)
        }
        return when (cause) {
            is UnknownHostException -> HttpError(
                HttpError.CODE_NETWORK_UNAVAILABLE, "网络不可用", cause
            )
            is SocketTimeoutException -> HttpError(
                HttpError.CODE_TIMEOUT, "请求网络超时", cause
            )
            is SSLHandshakeException -> HttpError(
                HttpError.CODE_CONNECT_FAILED, "安全连接失败，请检查证书或网络~", cause
            )
            is SSLException -> HttpError(
                HttpError.CODE_CONNECT_FAILED, "安全连接失败，请检查网络~", cause
            )
            is EOFException -> HttpError(
                HttpError.CODE_CONNECT_FAILED, "连接已断开，请稍后重试", cause
            )
            is HttpException -> HttpError(
                cause.code(), convertStatusCode(cause), cause
            )
            is JsonParseException, is ParseException, is JavaTextParseException,
            is JSONException, is JsonIOException -> HttpError(
                HttpError.CODE_PARSE_ERROR, "数据解析错误", cause
            )
            is ConnectException -> HttpError(
                HttpError.CODE_CONNECT_FAILED, "连接服务器失败，请检查网络~", cause
            )
            else -> HttpError(
                HttpError.CODE_UNKNOWN, cause.message ?: "未知错误", cause
            )
        }
    }

    private fun convertStatusCode(httpException: HttpException): String {
        return when (httpException.code()) {
            500 -> "服务器发生错误"
            404 -> "请求地址不存在"
            403 -> "请求被服务器拒绝"
            401 -> "未授权"
            307 -> "请求被重定向到其他页面"
            else -> httpException.message()
                .takeIf { it.isNotBlank() }
                ?: "服务器返回错误(${httpException.code()})"
        }
    }
}
