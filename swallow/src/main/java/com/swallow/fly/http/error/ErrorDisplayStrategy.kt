package com.swallow.fly.http.error

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.swallow.fly.utils.FastUtils

/**
 * Strategy：错误「怎么展示」。
 *
 * 网络层（[com.swallow.fly.http.ResponseErrorListenerImpl]）只调用本接口，
 * 不知道具体是 Toast、Snackbar、日志还是无操作——库默认使用 [NoOpErrorDisplayStrategy]（无任何 UI 副作用）；
 * 宿主需要 Toast 时在 `FoundationConfig.Builder.errorDisplayStrategy(...)` 显式装配
 * [ToastErrorDisplayStrategy]，或在 Activity/Fragment 层用 `BaseUiStateViewModel.events` 自行展示。
 */
fun interface ErrorDisplayStrategy {
    fun display(error: HttpError)
}

/** 默认策略：不做任何展示（纯库行为，无 Context、无 UI 线程要求）。 */
object NoOpErrorDisplayStrategy : ErrorDisplayStrategy {
    override fun display(error: HttpError) = Unit
}

/**
 * 可选策略：用 Toast 展示错误文案（兼容 3.0.0-alpha02 之前 `ResponseErrorListenerImpl` 的行为）。
 *
 * 线程安全：非主线程调用会 post 到主线程；Context 为空时静默忽略。
 */
class ToastErrorDisplayStrategy(private val context: Context?) : ErrorDisplayStrategy {

    override fun display(error: HttpError) {
        val ctx = context ?: return
        val message = error.message
        if (Looper.myLooper() == Looper.getMainLooper()) {
            FastUtils.makeText(ctx, message)
        } else {
            Handler(Looper.getMainLooper()).post { FastUtils.makeText(ctx, message) }
        }
    }
}
