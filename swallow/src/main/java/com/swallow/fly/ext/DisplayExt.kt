package com.swallow.fly.ext

import android.content.Context

/**
 * 屏幕尺寸与单位换算扩展（3.0.0-alpha07 高频小扩展补齐）。
 *
 * 基于当前 `Context.resources.displayMetrics`；多窗口/分屏场景如需精确窗口尺寸请按需自行读取 WindowMetrics。
 */
fun Context.dp2px(dp: Float): Float = dp * resources.displayMetrics.density

fun Context.dp2px(dp: Int): Int = (dp * resources.displayMetrics.density + 0.5f).toInt()

fun Context.sp2px(sp: Float): Float = sp * resources.displayMetrics.scaledDensity

fun Context.sp2px(sp: Int): Int = (sp * resources.displayMetrics.scaledDensity + 0.5f).toInt()

fun Context.px2dp(px: Float): Float = px / resources.displayMetrics.density

fun Context.px2dp(px: Int): Int = (px / resources.displayMetrics.density + 0.5f).toInt()

fun Context.px2sp(px: Float): Float = px / resources.displayMetrics.scaledDensity

/** 屏幕宽度（px） */
val Context.screenWidth: Int
    get() = resources.displayMetrics.widthPixels

/** 屏幕高度（px） */
val Context.screenHeight: Int
    get() = resources.displayMetrics.heightPixels

/** 屏幕密度（dpi） */
val Context.screenDensityDpi: Int
    get() = resources.displayMetrics.densityDpi
