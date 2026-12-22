package com.swallow.fly.contract

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.lifecycle.Observer
import com.swallow.fly.base.event.BaseStateEvent
import com.swallow.fly.base.event.EventArgs
import com.swallow.fly.base.viewmodel.BaseViewModel
import com.swallow.fly.base.viewmodel.NonStickyLiveData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Moon M-2：`BaseViewModel.pageStateEvent` 必须「不丢事件、不重放」。
 *
 * 用 [InstantTaskExecutorRule] 让 LiveData 在 JVM 测试里同步执行（等价主线程），
 * 覆盖三条路径：主线程触发、后台线程 `postValue` 触发、观察者重订阅不重放。
 */
class BaseViewModelNonStickyTest {

    @get:Rule
    val instantTaskExecutorRule = InstantTaskExecutorRule()

    @Test
    fun `main thread trigger is delivered exactly once`() {
        val vm = BaseViewModel()
        val received = mutableListOf<BaseStateEvent>()
        val observer = Observer<BaseStateEvent> { received.add(it) }

        vm.pageStateEvent.observeForever(observer)
        vm.showToast("hello")

        assertEquals(1, received.size)
        assertEquals("hello", received[0].toastMsg)
        vm.pageStateEvent.removeObserver(observer)
    }

    @Test
    fun `background thread postValue is not lost`() {
        val live = NonStickyLiveData<String>()
        val received = mutableListOf<String>()
        live.observeForever(Observer { received.add(it) })

        val worker = Thread { live.postValue("from-bg") }
        worker.start()
        worker.join()

        assertEquals(listOf("from-bg"), received)
    }

    @Test
    fun `re-subscribing the same observer does not replay the previous event`() {
        val live = NonStickyLiveData<String>()
        val received = mutableListOf<String>()
        val observer = Observer<String> { received.add(it) }

        live.observeForever(observer)
        live.set("first")          // 第一次投递
        live.removeObserver(observer) // 模拟 View 销毁 / 停止观察
        live.observeForever(observer) // 模拟旋转后重新订阅

        assertEquals("旋转后不应重放上一次事件", listOf("first"), received)

        live.set("second")         // 新事件仍然要能收到
        assertEquals(listOf("first", "second"), received)
        live.removeObserver(observer)
    }

    @Test
    fun `two distinct observers each receive the event once`() {
        val live = NonStickyLiveData<BaseStateEvent>()
        val a = mutableListOf<BaseStateEvent>()
        val b = mutableListOf<BaseStateEvent>()
        live.observeForever(Observer { a.add(it) })
        live.observeForever(Observer { b.add(it) })

        live.set(BaseStateEvent(event = EventArgs.SHOW_TOAST, toastMsg = "x"))

        assertEquals(1, a.size)
        assertEquals(1, b.size)
    }

    @Test
    fun `kill app event still reaches the observer`() {
        val vm = BaseViewModel()
        val events = mutableListOf<EventArgs>()
        val observer = Observer<BaseStateEvent> { events.add(it.event) }
        vm.pageStateEvent.observeForever(observer)

        vm.killApp()

        assertEquals(listOf(EventArgs.KILL_APP), events)
        vm.pageStateEvent.removeObserver(observer)
    }

    @Test
    fun `a brand new observer after rotation never receives the previous event`() {
        val live = NonStickyLiveData<String>()
        val firstBatch = mutableListOf<String>()
        val firstObserver = Observer<String> { firstBatch.add(it) }

        live.observeForever(firstObserver)
        live.set("event-1")
        live.removeObserver(firstObserver)

        // 模拟旋转：Fragment 重建后在 onViewCreated 里新建了一个全新的 Observer 实例
        val secondBatch = mutableListOf<String>()
        val secondObserver = Observer<String> { secondBatch.add(it) }
        live.observeForever(secondObserver)

        assertTrue("全新 Observer 实例不应收到已消费的旧事件，实际=$secondBatch", secondBatch.isEmpty())

        live.set("event-2")
        assertEquals("新事件必须仍可投递", listOf("event-2"), secondBatch)
    }

    @Test
    fun `base view model new observer instance after re-subscribe gets no replay`() {
        val vm = BaseViewModel()
        val before = mutableListOf<String>()
        val o1 = Observer<BaseStateEvent> { before.add(it.toastMsg) }
        vm.pageStateEvent.observeForever(o1)

        vm.showToast("旧 Toast")
        vm.pageStateEvent.removeObserver(o1)

        val after = mutableListOf<String>()
        val o2 = Observer<BaseStateEvent> { after.add(it.toastMsg) }
        vm.pageStateEvent.observeForever(o2)

        assertTrue("重建后的新观察者不应重放旧 Toast，实际=$after", after.isEmpty())

        vm.showToast("新 Toast")
        assertEquals(listOf("新 Toast"), after)
    }

    @Test
    fun `no strong reference is kept to emitted values`() {
        val live = NonStickyLiveData<String>()
        val field = NonStickyLiveData::class.java.declaredFields.firstOrNull { it.name == "versionOf" }
        assertNull("不应再存在 versionOf（IdentityHashMap 会强引用事件值，造成泄漏）", field)

        val seenByField = NonStickyLiveData::class.java.declaredFields.first { it.name == "seenBy" }
        seenByField.isAccessible = true
        assertTrue("观察者表必须是弱引用实现", seenByField.get(live) is java.util.WeakHashMap<*, *>)
    }
}
