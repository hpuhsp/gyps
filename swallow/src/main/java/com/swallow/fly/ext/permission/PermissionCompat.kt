package com.swallow.fly.ext.permission

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * 权限请求的结构化结果。
 *
 * @property allGranted 本次请求的全部权限（去重后）是否均已授权
 * @property granted 已授权权限
 * @property denied 被拒绝但仍可再次向用户申请（`shouldShowRequestPermissionRationale == true`）的权限
 * @property permanentlyDenied 被永久拒绝（用户选择不再询问，需引导去应用设置页开启）的权限
 */
data class PermissionResult(
    val allGranted: Boolean,
    val granted: List<String>,
    val denied: List<String>,
    val permanentlyDenied: List<String>
) {
    companion object {
        /**
         * 纯逻辑分类：将系统授权结果与 rationale 判定整理为结构化 [PermissionResult]。
         *
         * 说明：Android 11+ 首次拒绝后再次申请前应结合 `shouldShowRequestPermissionRationale` 判断；
         * 当系统返回未授权且 rationale 为 `false` 时视作永久拒绝。`AndroidManifest` 未声明的权限也会落入永久拒绝。
         */
        @JvmStatic
        fun from(
            requested: Array<String>,
            grants: Map<String, Boolean>,
            shouldShowRationale: (String) -> Boolean = { true }
        ): PermissionResult {
            val unique = requested.distinct()
            val granted = ArrayList<String>(unique.size)
            val denied = ArrayList<String>()
            val permanentlyDenied = ArrayList<String>()
            for (permission in unique) {
                if (grants[permission] == true) {
                    granted.add(permission)
                } else if (shouldShowRationale(permission)) {
                    denied.add(permission)
                } else {
                    permanentlyDenied.add(permission)
                }
            }
            return PermissionResult(
                allGranted = granted.size == unique.size,
                granted = granted.toList(),
                denied = denied.toList(),
                permanentlyDenied = permanentlyDenied.toList()
            )
        }
    }
}

/**
 * 基于 Jetpack `ActivityResultContracts.RequestMultiplePermissions` 的轻量权限门面（3.0.0-alpha07 增量新轨）。
 *
 * - 不触碰 `EasyPermissions` 与 `BaseActivity.onRequestPermissionsResult`，与既有权限链路并存，零割裂；
 * - 必须在宿主 `ComponentActivity` / `Fragment` 注册期（如 `onCreate`/`onViewCreated` 早期、组件初始化阶段）
 *   通过 [rememberPermissionLauncher] 创建 [PermissionRequester]，内部使用 `registerForActivityResult`；
 * - 同时提供回调版 [PermissionRequester.launch] 与协程挂起版 [PermissionRequester.request]；
 * - 返回结构化 [PermissionResult]，对永久拒绝场景可用 [PermissionCompat.openAppSettings] 引导用户去设置页。
 */
class PermissionRequester internal constructor(
    private val launcher: ActivityResultLauncher<Array<String>>,
    private val shouldShowRationale: (String) -> Boolean,
    private val mainExecutor: (Runnable) -> Unit = { action ->
        if (Looper.myLooper() == Looper.getMainLooper()) {
            action.run()
        } else {
            Handler(Looper.getMainLooper()).post(action)
        }
    }
) {
    private data class Request(
        val permissions: Array<String>,
        val onResult: (PermissionResult) -> Unit,
        @Volatile var cancelled: Boolean = false,
        val onCancelled: (() -> Unit)? = null
    )

    private val lock = Any()
    private val queue = ArrayDeque<Request>()
    private var active: Request? = null

    /**
     * 使用创建 [rememberPermissionLauncher] 时传入的默认回调发起权限请求。
     * 若未设置默认回调将抛出 [IllegalStateException]。
     */
    fun launch(permissions: Array<String>) {
        val callback = onResult
            ?: throw IllegalStateException("未设置默认权限回调：请在 rememberPermissionLauncher(onResult) 提供回调，或使用 launch(permissions, onResult)")
        launch(permissions, callback)
    }

    fun launch(permissions: List<String>) {
        launch(permissions.toTypedArray())
    }

    /** 回调版：发起权限请求，结果通过 [onResult] 回调（主线程）。 */
    fun launch(permissions: Array<String>, onResult: (PermissionResult) -> Unit) {
        enqueue(Request(permissions.copyOf(), onResult))
    }

    fun launch(permissions: List<String>, onResult: (PermissionResult) -> Unit) {
        launch(permissions.toTypedArray(), onResult)
    }

    /** 协程挂起版：发起权限请求并挂起等待结果；协程取消会清理尚未执行的排队项。 */
    suspend fun request(permissions: Array<String>): PermissionResult = suspendCancellableCoroutine { continuation ->
        val request = Request(
            permissions = permissions.copyOf(),
            onResult = { result ->
                if (continuation.isActive) {
                    continuation.resume(result)
                }
            },
            onCancelled = {
                if (continuation.isActive) {
                    continuation.cancel()
                }
            }
        )
        continuation.invokeOnCancellation {
            request.cancelled = true
            synchronized(lock) {
                // 尚未执行的排队项可直接移除；若已是 active（系统弹窗已拉起）则只标记取消，
                // 其结果到达时被忽略并继续队列，避免阻塞后续权限请求。
                queue.remove(request)
            }
        }
        enqueue(request)
    }

    suspend fun request(permissions: List<String>): PermissionResult = request(permissions.toTypedArray())

    /** 默认回调（可在注册期传入，也可创建后赋值）；用于无显式回调的 [launch] 重载。 */
    var onResult: ((PermissionResult) -> Unit)? = null

    /** 注销 launcher：取消并清理进行中/排队请求，重复调用安全。 */
    fun unregister() {
        runCatching { launcher.unregister() }
        val pending: List<Request>
        synchronized(lock) {
            pending = ArrayList<Request>(queue.size + 1).apply {
                active?.let { add(it) }
                addAll(queue)
            }
            active = null
            queue.clear()
        }
        pending.forEach { request ->
            if (!request.cancelled) {
                request.cancelled = true
                request.onCancelled?.invoke()
            }
        }
    }

    internal fun onPermissionResult(grants: Map<String, Boolean>) {
        val done = synchronized(lock) {
            active.also { active = null }
        } ?: return
        if (!done.cancelled) {
            val result = PermissionResult.from(done.permissions, grants, shouldShowRationale)
            done.onResult(result)
        }
        launchNextIfAny()
    }

    private fun enqueue(request: Request) {
        if (request.cancelled) return
        val shouldLaunchNow = synchronized(lock) {
            if (request.cancelled) return
            if (active == null) {
                active = request
                true
            } else {
                queue.addLast(request)
                false
            }
        }
        if (shouldLaunchNow) {
            launchOnMain(request)
        }
    }

    private fun launchNextIfAny() {
        val next = synchronized(lock) {
            if (active == null && queue.isNotEmpty()) {
                queue.removeFirst().also { active = it }
            } else {
                null
            }
        }
        next?.let { launchOnMain(it) }
    }

    private fun launchOnMain(request: Request) {
        val action = Runnable {
            try {
                launcher.launch(request.permissions)
            } catch (e: Exception) {
                // 例如生命周期已销毁/launcher 已注销：不挂死调用方，按未授权失败回调并继续队列
                finishActiveWithFailure(request, e)
            }
        }
        mainExecutor(action)
    }

    private fun finishActiveWithFailure(request: Request, error: Exception) {
        val shouldComplete = synchronized(lock) {
            if (active === request) {
                active = null
                true
            } else {
                false
            }
        }
        if (shouldComplete && !request.cancelled) {
            request.onResult(
                PermissionResult(
                    allGranted = false,
                    granted = emptyList(),
                    denied = request.permissions.toList(),
                    permanentlyDenied = emptyList()
                )
            )
        }
        launchNextIfAny()
    }
}

/**
 * 在 `ComponentActivity` 注册期创建权限启动器（内部 `registerForActivityResult`）。
 *
 * 必须在 Activity 进入 STARTED 之前调用（通常为 `onCreate`/成员属性初始化阶段）。
 */
fun ComponentActivity.rememberPermissionLauncher(
    onResult: ((PermissionResult) -> Unit)? = null
): PermissionRequester {
    lateinit var requester: PermissionRequester
    val launcher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        requester.onPermissionResult(grants)
    }
    requester = PermissionRequester(
        launcher = launcher,
        shouldShowRationale = { permission -> shouldShowRequestPermissionRationale(permission) }
    )
    if (onResult != null) {
        requester.onResult = onResult
    }
    return requester
}

/**
 * 在 `Fragment` 注册期创建权限启动器（内部 `registerForActivityResult`）。
 *
 * 必须在 Fragment 进入 STARTED 之前调用（通常为 `onCreate` 或 `onViewCreated` 早期）。
 */
fun Fragment.rememberPermissionLauncher(
    onResult: ((PermissionResult) -> Unit)? = null
): PermissionRequester {
    lateinit var requester: PermissionRequester
    val launcher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        requester.onPermissionResult(grants)
    }
    requester = PermissionRequester(
        launcher = launcher,
        shouldShowRationale = { permission -> shouldShowRequestPermissionRationale(permission) }
    )
    if (onResult != null) {
        requester.onResult = onResult
    }
    return requester
}

/**
 * 权限/设置页辅助方法集合。
 */
object PermissionCompat {

    /**
     * 构造应用详情设置页的 data URI 字符串（纯逻辑，便于单测；不依赖 Android 运行时）。
     */
    @JvmStatic
    fun appSettingsUri(packageName: String): String = "package:$packageName"

    /**
     * 构造跳转应用详情设置页的 Intent（带 `FLAG_ACTIVITY_NEW_TASK`）。
     */
    @JvmStatic
    fun appSettingsIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse(appSettingsUri(context.packageName))
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /**
     * 跳转到当前应用的系统设置页（用于用户永久拒绝权限后引导开启）。
     *
     * @return true 表示成功启动设置页；false 表示设备无对应设置页（未抛出异常）
     */
    @JvmStatic
    fun openAppSettings(context: Context): Boolean {
        return try {
            context.startActivity(appSettingsIntent(context))
            true
        } catch (e: ActivityNotFoundException) {
            false
        }
    }

    /**
     * 判断单个权限是否已授权。
     */
    @JvmStatic
    fun isPermissionGranted(context: Context, permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }
}
