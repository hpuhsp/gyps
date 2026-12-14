package com.swallow.fly.base.view

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.viewbinding.ViewBinding
import com.swallow.fly.base.viewmodel.BaseUiStateViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Phase 3.5 新增的现代 Fragment 基类（UDF 双轨之一），与既有 `BaseFragment` 并存。
 *
 * 生命周期纪律（把 `BaseFragment` 的教训直接固化）：
 * - `_binding` **只在 `onDestroyView` 置空**（视图销毁即释放）；
 * - 所有收集都绑 `viewLifecycleOwner`，视图销毁自动取消，不会在回退栈里继续收事件；
 * - 不默认注册 EventBus。
 *
 * 用法：
 * ```
 *  * class OrderFragment : ModernFragment<FragmentOrderBinding>() {
 *     override val bindingInflater = FragmentOrderBinding::inflate
 *     private val vm: OrderViewModel by viewModels()
 *
 *     override fun onViewReady(view: View, savedInstanceState: Bundle?) {
 *         collectState(vm.state) { render(it) }
 *         collectEvents(vm.events) { handle(it) }
 *     }
 * }
 * ```
 */
abstract class ModernFragment<VB : ViewBinding> : Fragment() {

    private var _binding: VB? = null

    protected val isBindingAvailable: Boolean
        get() = _binding != null

    protected val binding: VB
        get() = requireNotNull(_binding) { "binding 只能在 onViewReady 之后访问" }

    protected abstract val bindingInflater: (LayoutInflater, ViewGroup?, Boolean) -> VB

    protected abstract fun onViewReady(view: View, savedInstanceState: Bundle?)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = bindingInflater(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        onViewReady(view, savedInstanceState)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    /** 绑定 `viewLifecycleOwner`，`STARTED` 期间收集状态。 */
    protected fun <S> collectState(state: StateFlow<S>, block: (S) -> Unit) {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                state.collect { block(it) }
            }
        }
    }

    /** 绑定 `viewLifecycleOwner`，收集不重放的一次性事件。 */
    protected fun <E> collectEvents(events: Flow<E>, block: suspend (E) -> Unit) {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                events.collect { block(it) }
            }
        }
    }

    protected fun <S : Any, E : Any> bind(
        viewModel: BaseUiStateViewModel<S, E>,
        onState: (S) -> Unit,
        onEvent: suspend (E) -> Unit
    ) {
        collectState(viewModel.state, onState)
        collectEvents(viewModel.events, onEvent)
    }
}
