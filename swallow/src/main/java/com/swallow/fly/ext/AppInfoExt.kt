package com.swallow.fly.ext

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build

/**
 * 应用版本与调试态信息扩展（3.0.0-alpha07 高频小扩展补齐）。
 */

/** 应用版本名（`versionName`），读取失败返回空串 */
val Context.appVersionName: String
    get() = try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: ""
    } catch (e: PackageManager.NameNotFoundException) {
        ""
    }

/** 应用版本号（`longVersionCode` on API 28+，低版本回退 `versionCode`），读取失败返回 0 */
val Context.appVersionCode: Long
    get() = try {
        val info = packageManager.getPackageInfo(packageName, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
    } catch (e: PackageManager.NameNotFoundException) {
        0L
    }

/** 是否 Debug 构建（基于 `ApplicationInfo.FLAG_DEBUGGABLE`） */
val Context.isAppDebug: Boolean
    get() = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
