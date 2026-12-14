package com.swallow.fly.base.viewmodel

import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.Observer
import java.util.WeakHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * 非粘性 [MutableLiveData]：同一个事件不会被重放（含旋转 / 视图重建后**新建的**观察者实例）。
 *
 * 背景：`LiveData` 天生「粘性」——观察者重新进入活跃态（旋转、返回栈恢复、重新订阅）会立刻收到最后一次值，
 * 于是「一次性的 UI 事件」（弹一次 Toast、跳一次登录页）会被重放。
 *
 * ## 实现：投递水位（不是 per-observer 身份表）
 *
 * - `currentVersion`：每 `setValue` / `postValue` 单调 +1，标记当前值的「代次」。
 * - `lastDeliveredVersion`：**全局投递水位**，记录已被投递过的最高代次。
 * - `seenBy`：`WeakHashMap<Observer, Long>`，记录每个观察者已消费的代次；**新观察者注册时以当时的水位播种**
 *   （`seenBy[observer] = lastDeliveredVersion`），所以「旋转后新建的 Observer 实例」起点就是已消费水位，
 *   旧事件不会被重放；同一时刻的多个活跃观察者水位都低于当前代次，仍能各收一次。
 *
 * ## 语义边界（读这里）
 *
 * - **单次后台事件不丢**：`postValue` 在主线程投递时不会被丢弃。
 * - **极短间隔连续 `postValue` 会按 `LiveData` 固有语义合并**（只保留最后一次）——本类不改变父类行为，
 *   不承诺「N 次连续 postValue 收到 N 次」。需要严格逐条不丢的事件请用 `BaseUiStateViewModel` 的 `Channel`。
 * - `setValue` 仍要求主线程（与 `MutableLiveData` 一致）。
 * - 本类不持有任何值实例的强引用（早期版本用过的 `IdentityHashMap` 已移除），只有观察者的弱引用表。
 */
class NonStickyLiveData<T : Any> : MutableLiveData<T>() {

    /** 当前值的代次（每发射一次 +1）。 */
    private val currentVersion = AtomicLong(0L)

    /** 全局投递水位：已被投递过的最高代次。 */
    @Volatile
    private var lastDeliveredVersion: Long = 0L

    /** 观察者 → 已消费代次；弱引用，观察者被回收后条目自动消失。 */
    private val seenBy: MutableMap<Observer<in T>, Long> = WeakHashMap()

    /** 公开入口：等价于 `setValue`（`LiveData.setValue` 是 protected，外部只能通过它写入）。 */
    fun set(value: T) = setValue(value)

    /** 公开入口：等价于 `postValue`（后台线程写；短间隔连续调用按父类语义合并）。 */
    fun post(value: T) = postValue(value)

    override fun setValue(value: T) {
        currentVersion.incrementAndGet()
        super.setValue(value)
    }

    override fun postValue(value: T) {
        currentVersion.incrementAndGet()
        super.postValue(value)
    }

    override fun observe(owner: LifecycleOwner, observer: Observer<in T>) {
        seed(observer)
        super.observe(owner, Observer { value -> deliver(observer, value) })
    }

    override fun observeForever(observer: Observer<in T>) {
        seed(observer)
        super.observeForever(Observer { value -> deliver(observer, value) })
    }

    override fun removeObserver(observer: Observer<in T>) {
        // 保留 seenBy 里的记录：同一实例重新订阅不能重放；WeakHashMap 保证观察者被回收后条目消失。
        super.removeObserver(observer)
    }

    /** 新观察者的起点 = 注册时刻的全局水位：注册之前发射过的事件一律视为已消费。 */
    private fun seed(observer: Observer<in T>) {
        synchronized(seenBy) {
            if (!seenBy.containsKey(observer)) {
                seenBy[observer] = lastDeliveredVersion
            }
        }
    }

    private fun deliver(observer: Observer<in T>, value: T) {
        val version = currentVersion.get()
        val consumed = synchronized(seenBy) { seenBy[observer] ?: 0L }
        if (version <= consumed) {
            // 已消费（旋转 / 新建观察者重订阅时 LiveData 的重放）→ 丢弃
            return
        }
        synchronized(seenBy) {
            seenBy[observer] = version
            if (version > lastDeliveredVersion) {
                lastDeliveredVersion = version
            }
        }
        observer.onChanged(value)
    }
}
