package com.swallow.fly.base.view

import android.os.Bundle
import androidx.activity.viewModels
import androidx.annotation.LayoutRes
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.viewbinding.ViewBinding
import com.swallow.fly.base.viewmodel.BaseUiStateViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Phase 3.5 新增的现代 Activity 基类（UDF 双轨之一），与既有 `BaseActivity` 并存。
 *
 * 设计约束（Moon #10）：
 * - 泛型基类**不能**标 `@AndroidEntryPoint`（Hilt 限制），由具体子类自行标注；
 * - **不默认注册 EventBus**：需要事件总线的项目自行 `EventBus.register`，基类不替你做决定；
 * - **不强制 `modelClass` 泛型、不反射推导 ViewModel**：直接 `val vm: MyVm by viewModels()`，类型安全；
 * - 状态与事件通过 [collectState] / [collectEvents] 在 `STARTED` 期间收集，后台自动停止（省电、防泄漏）。
 *
 * 用法：
 * ```
 *  * class OrderActivity : ModernActivity<ActivityOrderBinding>() {
 *     override val bindingInflater = ActivityOrderBinding::inflate
 *     private val vm: OrderViewModel by viewModels()
 *
 *     override fun onViewReady(savedInstanceState: Bundle?) {
 *         collectState(vm.state) { render(it) }
 *         collectEvents(vm.events) { handle(it) }
 *     }
 * }
 * ```
 */
abstract class ModernActivity<VB : ViewBinding> : AppCompatActivity() {

    private var _binding: VB? = null

    /** 视图是否仍存活。 */
    protected val isBindingAvailable: Boolean
        get() = _binding != null

    /** 绑定对象（仅在 `setContentView` 之后、`onDestroy` 之前可用）。 */
    protected val binding: VB
        get() = requireNotNull(_binding) { "binding 只能在 onViewReady 之后访问" }

    /** 子类提供 inflate 方法，例如 `ActivityOrderBinding::inflate`。 */
    protected abstract val bindingInflater: (android.view.LayoutInflater) -> VB

    /** 视图就绪（等价于 `onCreate` 末尾，但保证 binding 已可用）。 */
    protected abstract fun onViewReady(savedInstanceState: Bundle?)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        _binding = bindingInflater(layoutInflater)
        setContentView(binding.root)
        onViewReady(savedInstanceState)
    }

    override fun onDestroy() {
        _binding = null
        super.onDestroy()
    }

    /** 在 `STARTED` 期间收集状态；离开 `STARTED` 自动取消，回来重新收集（状态会重放最新值）。 */
    protected fun <S> collectState(state: StateFlow<S>, block: (S) -> Unit) {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                state.collect { block(it) }
            }
        }
    }

    /** 在 `STARTED` 期间收集一次性事件；不重放。 */
    protected fun <E> collectEvents(events: Flow<E>, block: suspend (E) -> Unit) {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                events.collect { block(it) }
            }
        }
    }

    /** 便捷方法：绑定一个 [BaseUiStateViewModel] 的状态与事件。 */
    protected fun <S : Any, E : Any> bind(
        viewModel: BaseUiStateViewModel<S, E>,
        onState: (S) -> Unit,
        onEvent: suspend (E) -> Unit
    ) {
        collectState(viewModel.state, onState)
        collectEvents(viewModel.events, onEvent)
    }
}
