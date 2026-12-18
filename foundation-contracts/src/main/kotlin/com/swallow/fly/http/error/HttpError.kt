package com.swallow.fly.http.error

/**
 * 结构化的网络/业务错误描述（与 UI 无关，纯数据）。
 *
 * P0/P1 重构（3.0.0-alpha03）：把「错误长什么样」与「错误怎么展示」拆开——
 * 网络层只产出 [HttpError]，展示由 [ErrorDisplayStrategy] 决定；
 * 这样库内不再直接依赖 Toast / Context 生命周期。
 */
data class HttpError(
    val code: Int,
    val message: String,
    val cause: Throwable? = null
) {
    companion object {
        const val CODE_UNKNOWN = -1
        const val CODE_NETWORK_UNAVAILABLE = -1001
        const val CODE_TIMEOUT = -1002
        const val CODE_CONNECT_FAILED = -1003
        const val CODE_PARSE_ERROR = -1004
    }
}

/**
 * Strategy：把底层 Throwable 映射为稳定的 [HttpError]。
 *
 * 实现必须**纯函数**、不依赖 Android Context、不产生副作用（不打日志、不弹 UI）。
 */
fun interface ErrorMapper {
    fun map(cause: Throwable?): HttpError
}
