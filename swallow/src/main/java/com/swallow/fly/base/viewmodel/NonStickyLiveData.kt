package com.swallow.fly.base.viewmodel

import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.Observer
import java.util.Collections
import java.util.IdentityHashMap
import java.util.WeakHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * 非粘性 [MutableLiveData]：同一个值不会被同一个观察者重复消费。
 *
 * 背景：`LiveData` 天生「粘性」——观察者重新进入活跃态（旋转、返回栈恢复、重新订阅）会立刻收到最后一次值，
 * 于是「一次性的 UI 事件」（弹一次 Toast、跳一次登录页）会被重放。
 *
 * 实现要点：
 * 1. **单调递增版本号**：`setValue` / `postValue` 都会先给值盖上递增版本号（按**实例身份**记录，避免 data class 值相等的误判），
 *    因此主线程与后台线程触发都不会丢事件，也不需要照搬 `SingleLiveEvent` 那种「只消费一次 + postValue 不覆写」的做法。
 * 2. **按观察者记录已消费版本**：投递前比较「值的版本」与「该观察者已消费版本」，`<=` 则丢弃，
 *    从而实现「旋转 / 重订阅不重放」；不同观察者互不影响。
 * 3. 不改变公开类型：`BaseViewModel.pageStateEvent` 仍然是 `LiveData<BaseStateEvent>`。
 *
 * 注意：本类不做线程切换，`setValue` 仍旧要求主线程（与 `MutableLiveData` 一致）。
 */
class NonStickyLiveData<T : Any> : MutableLiveData<T>() {

    /** 值实例 → 版本号（IdentityHashMap：同一个 data class 的不同实例互不影响） */
    private val versionOf: MutableMap<T, Long> =
        Collections.synchronizedMap(IdentityHashMap())

    /** 观察者 → 已消费的版本号（WeakHashMap：观察者被回收后自动清理） */
    private val consumedBy: MutableMap<Observer<in T>, Long> = WeakHashMap()

    private val sequence = AtomicLong(0L)

    /** 公开入口：等价于 `setValue`（`LiveData.setValue` 是 protected，外部只能通过它写入）。 */
    fun set(value: T) = setValue(value)

    /** 公开入口：等价于 `postValue`（后台线程写）。 */
    fun post(value: T) = postValue(value)

    private fun stamp(value: T) {
        versionOf[value] = sequence.incrementAndGet()
    }

    override fun setValue(value: T) {
        stamp(value)
        super.setValue(value)
    }

    override fun postValue(value: T) {
        stamp(value)
        super.postValue(value)
    }

    override fun observe(owner: LifecycleOwner, observer: Observer<in T>) {
        super.observe(owner, Observer { value -> deliver(observer, value) })
    }

    override fun observeForever(observer: Observer<in T>) {
        super.observeForever(Observer { value -> deliver(observer, value) })
    }

    override fun removeObserver(observer: Observer<in T>) {
        // 保留 consumedBy 里该观察者的已消费版本：旋转 / 视图重建后重新订阅同一观察者时不能重放；
        // consumedBy 是 WeakHashMap，观察者被回收后条目自动消失，不会泄漏。
        super.removeObserver(observer)
    }

    override fun removeObservers(owner: LifecycleOwner) {
        super.removeObservers(owner)
    }

    private fun deliver(observer: Observer<in T>, value: T) {
        val version = versionOf[value] ?: 0L
        val consumed = synchronized(consumedBy) { consumedBy[observer] ?: 0L }
        if (version <= consumed) {
            // 该观察者已经消费过这个值（旋转 / 重订阅），不再重放
            return
        }
        synchronized(consumedBy) { consumedBy[observer] = version }
        observer.onChanged(value)
    }
}
