package com.swallow.fly.ext

import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * 3.0.0-alpha08：dream-whale 的轻量现代沉浸式能力（替代 legacy-compat 的 ImmersionBar）。
 *
 * 基于 Jetpack `ComponentActivity.enableEdgeToEdge()` + `WindowInsetsControllerCompat`：
 * - 默认透明状态栏/导航栏 + 自动深浅色 scrim；
 * - 可通过 [isAppearanceLightStatusBars] / [isAppearanceLightNavigationBars] 显式覆盖系统栏图标深浅
 *   （传 null 表示交由 `SystemBarStyle.auto` 按系统暗色模式自动决定）；
 * - 不依赖旧的 `ImmersionBar`，新项目仅依赖 `dream-whale` 即可获得现代 edge-to-edge 能力。
 */
fun ComponentActivity.enableEdgeToEdgeCompat(
    statusBarStyle: SystemBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
    navigationBarStyle: SystemBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
    isAppearanceLightStatusBars: Boolean? = null,
    isAppearanceLightNavigationBars: Boolean? = null
) {
    enableEdgeToEdge(statusBarStyle = statusBarStyle, navigationBarStyle = navigationBarStyle)
    val controller: WindowInsetsControllerCompat = WindowCompat.getInsetsController(window, window.decorView)
    if (isAppearanceLightStatusBars != null) {
        controller.isAppearanceLightStatusBars = isAppearanceLightStatusBars
    }
    if (isAppearanceLightNavigationBars != null) {
        controller.isAppearanceLightNavigationBars = isAppearanceLightNavigationBars
    }
}
