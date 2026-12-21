package com.swallow.fly.ext

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast

fun Context.toast(value: String) = toast { value }

inline fun Context.toast(value: () -> String) =
        Toast.makeText(this, value(), Toast.LENGTH_SHORT).show()

/**
 * 主线程安全 Toast：当前已在主线程时直接展示，否则切到主线程展示。
 *
 * 3.0.0-alpha07：底座 `BaseActivity` / `BaseFragment` 改用本方法，移除对 `utilcodex` `ToastUtils` 的直接依赖。
 */
fun Context.toastOnMain(message: CharSequence) {
    val text = message.toString()
    if (Looper.myLooper() == Looper.getMainLooper()) {
        Toast.makeText(applicationContext, text, Toast.LENGTH_SHORT).show()
    } else {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(applicationContext, text, Toast.LENGTH_SHORT).show()
        }
    }
}

