package com.swallow.fly.base.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * Phase 3.5 新增的现代 UDF（单向数据流）基类，与既有 [BaseViewModel] 双轨并存。
 *
 * - 状态：[state] 是不可变 `StateFlow<S>`，**会重放**（旋转 / 重订阅后界面立即拿到当前状态，这正是状态该有的行为）。
 * - 事件：[events] 是一次性事件通道，**不会重放**（弹 Toast、跳页面只消费一次）。
 *
 * 与旧基类的区别（也是它存在的理由）：
 * - 旧 `BaseViewModel` 用 `LiveData` 承载「状态 + 事件」，事件天然粘性，只能靠 `NonStickyLiveData` 打补丁；
 * - 新基类把两者彻底分开：状态用 `StateFlow`、事件用 `Channel`，不需要任何 suppress。
 *
 * 迁移策略：**只对新页面开放**。既有页面继续用 `BaseViewModel`，不做批量改造。
 *
 * 3.0.0-alpha04（Additive）：
 * - 保留无参构造 `BaseUiStateViewModel()`（兼容既有子类）；
 * - 新增可选 `SavedStateHandle` 构造重载：`class X @Inject constructor(handle: SavedStateHandle) :
 *   BaseUiStateViewModel<S, E>(handle)`（Hilt `@HiltViewModel` 原生支持），提供 [savedState] /
 *   [putSavedState] 便捷读写；
 * - 通用分页状态模板 `PagingUiState<T>` 已迁入 `:foundation-contracts`（同包名 `com.swallow.fly.base.viewmodel`）。
 */
abstract class BaseUiStateViewModel<S : Any, E : Any> : ViewModel {

    private var _savedStateHandle: SavedStateHandle? = null

    /** 可选的 SavedStateHandle（仅在通过带参构造创建时非空）。 */
    protected val savedStateHandle: SavedStateHandle?
        get() = _savedStateHandle

    /** 兼容无参构造（Hilt 直接 @Inject constructor() 或测试子类）。 */
    constructor() : super()

    /** 可选 SavedStateHandle 构造重载（3.0.0-alpha04 新增）；handle 由 Hilt 注入并保存在属性中。 */
    constructor(savedStateHandle: SavedStateHandle) : super() {
        _savedStateHandle = savedStateHandle
    }

    /** 读取持久化状态；无句柄或不存在时返回 [defaultValue]。 */
    protected fun <T> savedState(key: String, defaultValue: T): T =
        _savedStateHandle?.get<T>(key) ?: defaultValue

    /** 写入持久化状态（无句柄时为 no-op，不抛异常）。 */
    protected fun putSavedState(key: String, value: Any?) {
        _savedStateHandle?.set(key, value)
    }

    /** 初始状态（构造期调用一次，必须是纯函数、不依赖 Android 上下文）。 */
    protected abstract fun initialState(): S

    private val _state = MutableStateFlow(initialState())

    /** 界面状态（粘性，可重放）。 */
    val state: StateFlow<S> = _state.asStateFlow()

    private val _events = Channel<E>(Channel.BUFFERED)

    /** 一次性事件（非粘性，不重放）。 */
    val events: Flow<E> = _events.receiveAsFlow()

    /** 当前状态快照。 */
    protected val currentState: S
        get() = _state.value

    /** 以 reducer 方式更新状态（保证不可变语义，不直接暴露 MutableStateFlow）。 */
    protected fun setState(reducer: (S) -> S) {
        _state.value = reducer(_state.value)
    }

    /** 发送一次性事件。缓冲区满时丢弃并返回 false（事件不应阻塞 UI 线程）。 */
    protected fun sendEvent(event: E): Boolean = _events.trySend(event).isSuccess
}
