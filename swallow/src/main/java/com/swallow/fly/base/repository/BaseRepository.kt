package com.swallow.fly.base.repository

import com.swallow.fly.http.RetryPolicy
import com.swallow.fly.http.applyRetryPolicy
import com.swallow.fly.http.manager.IRepositoryManager
import com.swallow.fly.http.manager.RepositoryManager
import com.swallow.fly.http.result.HttpResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import javax.inject.Inject

/**
 * 错误处理契约。
 *
 * `RepositoryManager` 实现它（Phase 3.5 起），因此 [BaseRepository] 可以在纯 JVM 单测里
 * 用假实现替换掉「需要 Android Application / 网络栈」的真实实现（Moon M-1 的 testability seam）。
 */
interface ErrorHandler {
    /**
     * 把底层异常转换成对上层有意义的异常（例如把 HTTP 401 转成登录过期）。
     * 返回 null 表示「不需要替换」，调用方应保留原异常。
     */
    fun handleResponseError(cause: Throwable?): Throwable?
}

/**
 * @Description:
 * 调用实例如下（注意 Kotlin Flow 操作符顺序；Phase 3.5 起推荐直接用 [safeApiFlow]）：
 *
 * ```
 * fun fetchOfflineBasicData(userCode: String): Flow<HttpResult<OfflineBasicData>> =
 *     safeApiFlow { obtainService(CommonService::class.java).fetchOfflineBasicData(userCode) }
 * ```
 *
 * [safeApiFlow] 已经做了三件事：切 `Dispatchers.IO`、捕获异常、把异常交给 [handleError] 后
 * 以 `HttpResult.Failure` 发射（**不会**引入 `HttpResult.Error` 之类的新变体）。
 *
 * 旧的写法（仍可用，等价于 `safeApiFlow` 的手写版）：
 * ```
 * return flow {
 *     val response = obtainService(CommonService::class.java).fetchOfflineBasicData(userCode)
 *     emit(HttpResult.Success(response))
 * }
 *     .retry(1)
 *     .flowOn(Dispatchers.IO)
 *     .catch { emit(HttpResult.Failure(handleError(it) ?: it)) }
 * ```
 * @Author:   Hsp
 * @Email:    1101121039@qq.com
 * @CreateTime:     2020/8/24 12:00
 * @UpdateRemark:    Phase 3.5：新增 ErrorHandler seam 与 safeApiFlow 模板方法，原有 API 全部保留
 */
abstract class BaseRepository {

    /**
     * 测试/自定义注入用的错误处理来源。
     *
     * 只在通过 [BaseRepository] 的带参构造器创建时非空（见下方 `constructor(handler)`）；
     * 生产路径永远是 Hilt 字段注入，此字段保持 null。
     */
    private var injectedHandler: ErrorHandler? = null

    /**
     * 构造器注入的 RepositoryManager（3.0.0-alpha03 推荐路径；3.0.0-alpha05 起类型收敛为
     * [IRepositoryManager] 接口，同时保留原 `RepositoryManager` 构造重载以维持 ABI）。
     */
    private var injectedManager: IRepositoryManager? = null

    /**
     * 生产用无参构造：兼容 3.0.0-alpha02 及之前（依赖 Hilt 字段注入 [repositoryManager]）。
     * 新代码请使用 `@Inject constructor(rm: RepositoryManager) : BaseRepository(rm)`；
     * 字段注入计划在 4.0 移除。
     */
    constructor() : super()

    /**
     * 纯 JVM 测试用的构造器重载：直接传入错误处理实现（推荐传 `ErrorHandler` 假实现，
     * 而不是伪造 final 的 `RepositoryManager`——后者需要 Android Application 与 Retrofit）。
     */
    protected constructor(handler: ErrorHandler) : this() {
        injectedHandler = handler
    }

    /**
     * 构造器注入路径（3.0.0-alpha03 新增，推荐）：不再依赖 Hilt 字段注入。
     *
     * 下游写法：
     * ```
     * class CommonRepository @Inject constructor(rm: RepositoryManager) : BaseRepository(rm)
     * ```
     */
    protected constructor(repositoryManager: RepositoryManager) : this() {
        injectedManager = repositoryManager
    }

    /**
     * 3.0.0-alpha05：面向 [IRepositoryManager] 接口的构造注入（Additive，保留 `RepositoryManager`
     * 重载不破 ABI）。下游可写：
     * ```
     * class CommonRepository @Inject constructor(rm: IRepositoryManager) : BaseRepository(rm)
     * ```
     */
    protected constructor(repositoryManager: IRepositoryManager) : this() {
        injectedManager = repositoryManager
    }

    /**
     * 全局数据请求处理（字段注入兼容路径，3.0.0-alpha03 起标记为待移除，优先用构造器注入）。
     */
    @Deprecated("优先使用 @Inject constructor(rm: IRepositoryManager) : BaseRepository(rm)；字段注入将在 4.0 移除")
    @Inject
    lateinit var repositoryManager: RepositoryManager
    // 可拓展配置网络缓存逻辑
//    @Inject
//    RxCache

    /** 取当前可用的 RepositoryManager（构造器注入优先，其次 Hilt 字段注入，都没有则 null）。 */
    private fun managerOrNull(): IRepositoryManager? =
        injectedManager ?: if (::repositoryManager.isInitialized) repositoryManager else null

    /**
     * 错误处理来源（seam）。
     *
     * 默认用构造注入的 `RepositoryManager` 或 Hilt 注入的字段；纯 JVM 单测里覆写它返回假实现即可，
     * 不需要构造 Android `Application`，也不需要 mockito-inline。
     */
    protected open fun errorHandler(): ErrorHandler? =
        injectedHandler ?: (managerOrNull() as? ErrorHandler)

    /**
     *=====================================网络基本配置================================================
     */
    fun <T> obtainService(service: Class<T>): T {
        val manager = managerOrNull()
            ?: throw IllegalStateException(
                "RepositoryManager 未注入：请使用 @Inject constructor(rm: IRepositoryManager) : BaseRepository(rm)，" +
                    "或确保 Hilt 已激活并注入字段（alpha02 兼容路径）"
            )
        return manager.obtainRetrofitService(service)
    }

    fun handleError(cause: Throwable?): Throwable? {
        return errorHandler()?.handleResponseError(cause) ?: cause
    }

    /**
     * 统一的安全请求模板：IO 线程执行、异常转 `HttpResult.Failure`。
     *
     * - 成功：发射 `HttpResult.Success(call())`
     * - 失败：发射 `HttpResult.Failure(handleError(t) ?: t)`
     * - 协程取消：**原样抛出** `CancellationException`，不吞掉取消信号（否则 Flow 无法正常终止）
     *
     * 注意：`HttpResult` 只有 `Success` / `Failure` 两个变体，本方法不会新增 `Error`。
     */
    protected fun <T> safeApiFlow(call: suspend () -> T): Flow<HttpResult<T>> =
        safeApiFlow(RetryPolicy.None, call)

    /**
     * 带显式重试策略的安全请求模板（3.0.0-alpha04，Additive；原单参重载保持 ABI 不变）。
     *
     * - 默认 `call()` 只执行一次；仅显式传 [RetryPolicy.Idempotent] 才允许幂等失败重试；
     * - 支持指数退避参数（`initialDelayMillis/backoffFactor/maxDelayMillis`），默认 0 延迟兼容 alpha03；
     * - 重试与异常捕获顺序：`flow { call } .applyRetryPolicy(policy) .catch { emit(Failure) }`，
     *   即每次重试都走同一完成原子；协程取消永远原样抛出。
     */
    protected fun <T> safeApiFlow(
        retryPolicy: RetryPolicy,
        call: suspend () -> T
    ): Flow<HttpResult<T>> = flow<HttpResult<T>> {
        emit(HttpResult.Success(call()))
    }
        .applyRetryPolicy(retryPolicy)
        .catch { t ->
            if (t is CancellationException) throw t
            emit(HttpResult.Failure(handleError(t) ?: t))
        }
        .flowOn(Dispatchers.IO)
}
