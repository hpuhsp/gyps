package com.swallow.fly.contract

import com.swallow.fly.base.viewmodel.BaseUiStateViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Moon #10 / 清单 #11：`BaseUiStateViewModel` 的三条核心语义
 * —— `StateFlow` 状态重放、`Channel` 事件不重放、状态 reducer 正确。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BaseUiStateViewModelTest {

    private data class UiState(val count: Int = 0, val loading: Boolean = false)

    private sealed interface UiEvent {
        data class Toast(val msg: String) : UiEvent
        data object NavigateHome : UiEvent
    }

    private class TestViewModel : BaseUiStateViewModel<UiState, UiEvent>() {
        override fun initialState(): UiState = UiState()

        fun increment() = setState { it.copy(count = it.count + 1) }
        fun startLoading() = setState { it.copy(loading = true) }
        fun toast(msg: String) { sendEvent(UiEvent.Toast(msg)) }
    }

    @Test
    fun `initial state is exposed immediately`() = runTest {
        val vm = TestViewModel()
        assertEquals(UiState(), vm.state.value)
    }

    @Test
    fun `state flow replays the current state to a late collector`() = runTest {
        val vm = TestViewModel()
        vm.increment()
        vm.increment()
        vm.startLoading()

        // 迟到的收集者（模拟旋转后重新订阅）应立刻拿到最新状态
        val latest = vm.state.first()

        assertEquals(UiState(count = 2, loading = true), latest)
    }

    @Test
    fun `state reducer keeps immutability`() = runTest {
        val vm = TestViewModel()
        val before = vm.state.value
        vm.increment()

        assertEquals(0, before.count)
        assertEquals(1, vm.state.value.count)
    }

    @Test
    fun `channel events are delivered in order without replay`() = runTest {
        val vm = TestViewModel()
        vm.toast("first")

        val first = vm.events.first()
        assertEquals(UiEvent.Toast("first"), first)

        // 已经消费过的事件不会重放：第二次 first() 只有在有新事件时才返回
        vm.toast("second")
        val second = vm.events.first()
        assertEquals(UiEvent.Toast("second"), second)
    }

    @Test
    fun `late collector does not receive already consumed events`() = runTest {
        val vm = TestViewModel()
        vm.toast("already-sent")

        // 先由「界面 A」消费掉
        assertEquals(UiEvent.Toast("already-sent"), vm.events.first())

        // 「界面 B」迟到订阅：不应再收到旧事件；只收新事件
        val received = mutableListOf<UiEvent>()
        val job = launch { vm.events.take(1).toList(received) }
        vm.toast("new-one")
        job.join()

        assertEquals(listOf<UiEvent>(UiEvent.Toast("new-one")), received)
    }

    @Test
    fun `multiple state updates end in the latest snapshot`() = runTest {
        val vm = TestViewModel()
        vm.increment()
        vm.increment()
        vm.increment()

        assertEquals(3, vm.state.value.count)
        // 晚到的收集者拿到的就是最新快照（StateFlow 的状态重放语义）
        assertEquals(3, vm.state.first().count)
    }
}
