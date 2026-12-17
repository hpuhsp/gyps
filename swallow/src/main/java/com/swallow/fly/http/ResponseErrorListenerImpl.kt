package com.swallow.fly.http

import android.content.Context
import com.swallow.fly.http.error.DefaultErrorMapper
import com.swallow.fly.http.error.ErrorDisplayStrategy
import com.swallow.fly.http.error.ErrorMapper
import com.swallow.fly.http.error.ToastErrorDisplayStrategy
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * @Description: 自定义全局错误处理（3.0.0-alpha03 去 UI 化）。
 *
 * 职责拆分（Strategy）：
 * - [ErrorMapper]：`Throwable → HttpError`（纯函数，文案映射）；
 * - [ErrorDisplayStrategy]：`HttpError → 怎么展示`（默认 `NoOpErrorDisplayStrategy`，库不再直接弹 Toast）。
 *
 * `handleResponseError` 返回值语义保持不变：返回原异常（`ErrorHandler` seam 会回落到原异常给
 * `HttpResult.Failure`）。
 *
 * 兼容：旧 `ResponseErrorListenerImpl(context)` 构造器保留（行为 = 默认映射 + Toast），
 * 供 3.0.0-alpha02 及之前的下游源码直接使用；已标记 @Deprecated，建议改用
 * `FoundationConfig.Builder.errorDisplayStrategy(ToastErrorDisplayStrategy(context))` 或
 * 传无参 Hilt 注入的 `ResponseErrorListenerImpl`。
 *
 * @Author:   Hsp
 * @Email:    1101121039@qq.com
 * @CreateTime:     2020/9/12 17:37
 * @UpdateRemark:    3.0.0-alpha03：Toast 移出网络层（ErrorMapper + ErrorDisplayStrategy）
 */
@Singleton
class ResponseErrorListenerImpl @Inject constructor(
    private val errorMapper: ErrorMapper,
    private val errorDisplayStrategy: ErrorDisplayStrategy
) : ResponseErrorListener {

    /**
     * 旧构造器（兼容 alpha02 下游）：等价于「默认映射 + Toast 展示」。
     */
    @Deprecated(
        "改为构造注入 (ErrorMapper, ErrorDisplayStrategy)，或在 FoundationConfig.Builder " +
            "显式配置 errorDisplayStrategy(ToastErrorDisplayStrategy(context))"
    )
    constructor(context: Context) : this(DefaultErrorMapper(), ToastErrorDisplayStrategy(context))

    override fun handleResponseError(t: Throwable?): Throwable? {
        val error = errorMapper.map(t)
        Timber.tag("Catch-Error").w(t?.message)
        errorDisplayStrategy.display(error)
        return t
    }
}