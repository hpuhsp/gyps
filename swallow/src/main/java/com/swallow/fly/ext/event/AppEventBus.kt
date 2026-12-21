package com.swallow.fly.ext.event

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch

/**
 * 极简强类型应用内事件通道（3.0.0-alpha07 增量新轨，替代跨页 `EventBus` 的现代方案）。
 *
 * 使用约束（KDoc 明确约定）：
 * - **页面内单次事件请优先使用 [com.swallow.fly.base.viewmodel.BaseUiStateViewModel] 内置的 `Channel`**，
 *   它天然具备单消费者、一次性、与 UI 生命周期绑定等语义；
 * - [AppEventBus] 仅用于**少数跨页面强类型领域事件**（例如登录状态失效、全局配置刷新、账号切换）；
 * - **禁止无约束 `Any` 滥用**：禁止把页面 UI 状态、一次性导航指令、临时对象随意作为 `Any` 广播；
 * - `post` 为非挂起 best-effort 投递（缓冲容量 64，缓冲满时丢弃并返回 false）；需要可靠送达的调用方请使用 `suspend emit`。
 *
 * 实现：底层 `MutableSharedFlow<Any>(extraBufferCapacity = 64)`，无 replay，订阅方按 `reified` 类型过滤。
 */
object AppEventBus {

    private const val EXTRA_BUFFER_CAPACITY = 64

    private val _events = MutableSharedFlow<Any>(extraBufferCapacity = EXTRA_BUFFER_CAPACITY)

    /** 仅用于 inline 重绑定访问的发布视图；外部订阅请使用 [flowOf] 强类型接口。 */
    @PublishedApi
    internal val eventFlow: SharedFlow<Any>
        get() = _events

    /**
     * 非挂起发送（best-effort）：使用 `tryEmit` 投递，缓冲满时事件被丢弃（不抛异常）。
     * 需要确认投递结果时可使用 [tryPost]；本通道用于少量领域事件，请避免在循环或高频路径中大量投递。
     */
    fun post(event: Any) {
        _events.tryEmit(event)
    }

    /**
     * 非挂起发送并返回是否成功进入缓冲：缓冲满时返回 false（事件被丢弃）。
     */
    fun tryPost(event: Any): Boolean = _events.tryEmit(event)

    /**
     * 挂起发送：在缓冲满时挂起等待，保证事件不因缓冲溢出而静默丢失。
     */
    suspend fun emit(event: Any) {
        _events.emit(event)
    }

    /**
     * 强类型订阅：仅接收类型为 [T] 及其子类型的事件。
     *
     * @param T 事件类型；请使用明确的事件类（如 `data class SessionExpired(val reason: String)`），勿滥用 `Any`
     */
    inline fun <reified T : Any> flowOf(): Flow<T> = eventFlow.filterIsInstance<T>()

    /**
     * 在 [LifecycleOwner] 生命周期内收集 [T] 类型事件：基于 `repeatOnLifecycle(STARTED)` 自动启停，
     * 仅在 STARTED/RESUMED 状态收集，进入 DESTROYED 后自动取消。
     *
     * @return 收集协程 [Job]，调用方可按需取消
     */
    inline fun <reified T : Any> LifecycleOwner.collectEvent(
        minActiveState: Lifecycle.State = Lifecycle.State.STARTED,
        noinline collector: suspend (T) -> Unit
    ): Job = lifecycleScope.launch {
        repeatOnLifecycle(minActiveState) {
            AppEventBus.flowOf<T>().collect { event ->
                collector(event)
            }
        }
    }
}
