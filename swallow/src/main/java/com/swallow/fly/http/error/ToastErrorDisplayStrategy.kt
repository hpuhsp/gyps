package com.swallow.fly.http.error

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.swallow.fly.utils.FastUtils

/**
 * 可选策略：用 Toast 展示错误文案（兼容 3.0.0-alpha02 之前 `ResponseErrorListenerImpl` 的行为）。
 *
 * 3.0.0-alpha04：纯契约 [ErrorDisplayStrategy] / [NoOpErrorDisplayStrategy] 已迁入
 * `:foundation-contracts`（同包名），本实现因依赖 Android `Context` 留在 `swallow`。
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
