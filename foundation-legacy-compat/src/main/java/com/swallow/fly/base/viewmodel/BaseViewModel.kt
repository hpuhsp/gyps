package com.swallow.fly.base.viewmodel

import androidx.lifecycle.*
import com.swallow.fly.base.ViewBehavior
import com.swallow.fly.base.event.BaseStateEvent
import com.swallow.fly.base.event.EventArgs

/**
 * @Description:
 * @Author: Hsp
 * @Email:  1101121039@qq.com
 * @CreateTime: 2020/8/24 10:25
 * @UpdateRemark:
 */
open class BaseViewModel : ViewModel(), ViewBehavior, LifecycleObserver {
    /**
     * 可基于此类进行扩展
     */
    /**
     * Phase 3.5（Moon M-2）：改为非粘性 LiveData —— 一次性 UI 事件在旋转 / 重订阅时不重放，
     * 公开类型仍是 `LiveData<BaseStateEvent>`，调用方代码零改动。
     */
    private val _pageStateEvent = NonStickyLiveData<BaseStateEvent>()
    val pageStateEvent: LiveData<BaseStateEvent> = _pageStateEvent

    val _failure = MutableLiveData<String>()
    val failure = _failure

    override fun showLoading(msg: Int) {
        _pageStateEvent.set(BaseStateEvent(event = EventArgs.SHOW_LOADING, message = msg))
    }

    override fun showLoading(msg: Int, cancelEnable: Boolean) {
        _pageStateEvent.set(BaseStateEvent(
            event = EventArgs.SHOW_LOADING,
            message = msg,
            cancelEnable = cancelEnable
        ))
    }

    override fun showConfirmDialog(content: String) {
        _pageStateEvent.set(BaseStateEvent(
            event = EventArgs.SHOW_CONFIRM,
            content = content
        ))
    }

    override fun hideAllDialog() {
        _pageStateEvent.set(BaseStateEvent(event = EventArgs.HIDE_DIALOG))
    }

    override fun showError(code: Int, message: String?) {
        _pageStateEvent.set(BaseStateEvent(
            event = EventArgs.SHOW_ERROR,
            code = code,
            errorMsg = message
        ))
    }

    override fun showToast(message: String) {
        _pageStateEvent.set(BaseStateEvent(
            event = EventArgs.SHOW_TOAST,
            toastMsg = message
        ))
    }

    override fun showToast(message: Int) {
        _pageStateEvent.set(BaseStateEvent(
            event = EventArgs.SHOW_TOAST,
            message = message
        ))
    }

    override fun startActivity(cls: Class<*>?) {

    }

    override fun killApp() {
        _pageStateEvent.set(BaseStateEvent(event = EventArgs.KILL_APP))
    }
}