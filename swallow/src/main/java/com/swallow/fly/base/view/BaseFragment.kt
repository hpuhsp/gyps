package com.swallow.fly.base.view

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.app.Dialog
import android.app.ProgressDialog
import android.content.Context
import android.content.DialogInterface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.Nullable
import androidx.fragment.app.Fragment
import androidx.lifecycle.Observer
import androidx.lifecycle.ViewModelProvider
import androidx.viewbinding.ViewBinding
import com.blankj.utilcode.util.ToastUtils
import com.google.android.material.snackbar.Snackbar
import com.swallow.fly.R
import com.swallow.fly.base.IFragment
import com.swallow.fly.base.event.EventArgs
import com.swallow.fly.base.viewmodel.BaseViewModel
import com.swallow.fly.widget.CustomProgressDialog
import org.greenrobot.eventbus.EventBus
import java.lang.Exception
import java.lang.reflect.ParameterizedType

/**
 * @Description: Fragment基类
 * @Author:   Hsp
 * @Email:    1101121039@qq.com
 * @CreateTime:     2020/8/24 10:06
 * @UpdateRemark:   更新说明：
 */
abstract class BaseFragment<VM : BaseViewModel, VB : ViewBinding> : Fragment(), IFragment {

    /**
     * ViewModel
     */
    abstract val modelClass: Class<VM>?

    @Nullable
    var mViewModel: VM? = null

    /**
     * ViewBinding
     */
    private var _binding: ViewBinding? = null
    abstract val bindingInflater: (LayoutInflater, ViewGroup?, Boolean) -> VB

    @Suppress("UNCHECKED_CAST")
    protected val binding: VB
        get() = _binding as VB

    /**
     * 视图是否仍存活（`_binding` 在 `onDestroyView` 置空）。
     * 下游在异步回调里访问 binding 前应先判断它，或使用 [withBinding]。
     */
    protected val isViewBindingAvailable: Boolean
        get() = _binding != null

    /**
     * 仅在视图存活时执行 [block]，否则直接跳过（用于列表回调、异步回包等场景）。
     */
    protected fun withBinding(block: (VB) -> Unit) {
        if (isViewBindingAvailable) {
            block(_binding as VB)
        }
    }

    lateinit var mContext: Context

    /**
     * 可进行扩展为自定义Dialog
     */
    private lateinit var loadingDialog: Dialog

    override fun onAttach(context: Context) {
        super.onAttach(context)
        mContext = context
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (useEventBus()) {
            EventBus.getDefault().register(this)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = bindingInflater.invoke(inflater, container, false)
        modelClass?.let {
            mViewModel = ViewModelProvider(this).get(it)
        }
        return requireNotNull(_binding).root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        initBaseDialog()
        if (null != mViewModel) {
            initBaseActionEvent()
        }
        initView()
    }

    /**
     * 全局配置
     *
     * Phase 3.5：观察者绑定 `viewLifecycleOwner`（原来绑 `this`，Fragment 视图销毁后仍占着观察者，
     * 用 `FragmentLiveDataObserve` 压制告警是掩盖问题——这里直接把根因去掉，不再需要 @SuppressLint）。
     */
    private fun initBaseActionEvent() {
        val viewModel = mViewModel ?: return
        viewModel.pageStateEvent.observe(viewLifecycleOwner, Observer {
            when (it.event) {
                EventArgs.SHOW_LOADING -> showLoading(getString(it.message), it.cancelEnable)
                EventArgs.DO_NOTHING, EventArgs.HIDE_DIALOG -> hideDialog()
                EventArgs.SHOW_ERROR -> {
                    showToast(it.errorMsg)
                }
                EventArgs.SHOW_CONFIRM -> {
                    hideDialog()
                    showConfirmDialog(it.content, true)
                }
                EventArgs.SHOW_TOAST -> {
                    if (it.toastMsg.isNotEmpty()) {
                        showToast(it.toastMsg)
                    } else {
                        if (it.message != 0) {
                            showToast(getString(it.message))
                        }
                    }
                }
                else -> {

                }
            }
        })
    }

    private fun initBaseDialog() {
        loadingDialog = if (showSystemProgress()) {
            ProgressDialog(mContext)
        } else {
            CustomProgressDialog(mContext)
        }
    }

    /**
     * Phase 3.5：视图销毁时释放 binding 与进度框（原来把 `_binding = null` 放在 `onDestroy`，
     * Fragment 进回退栈时 view 已销毁但 binding 仍持有旧视图 → 泄漏，并在视图重建时把 dialog 留在窗口上）。
     */
    override fun onDestroyView() {
        super.onDestroyView()
        dismissLoadingDialogSafely()
        _binding = null
    }

    override fun onDestroy() {
        super.onDestroy()
        if (useEventBus()) {
            EventBus.getDefault().unregister(this)
        }
        dismissLoadingDialogSafely()
    }

    /**
     * 安全关闭进度框：`loadingDialog` 是 lateinit，`onCreateView` 之前或初始化失败时未赋值，
     * 直接 `dismiss()` 会抛 `UninitializedPropertyAccessException`（Moon m-1 / m-2）。
     */
    private fun dismissLoadingDialogSafely() {
        if (::loadingDialog.isInitialized) {
            loadingDialog.dismiss()
        }
    }

    /*=======================================抽象方法==============================================*/
    abstract fun initView()
    /*=======================================重写方法==============================================*/

    override fun useEventBus(): Boolean {
        return false
    }

    /**
     * 是否显示系统进度条控件，默认为false，显示自定义菊花转。
     *
     * @deprecated `ProgressDialog` 自 Android O 起已被系统标记为 deprecated，新代码请使用
     * `CustomProgressDialog`（返回 false 或直接不覆写）。保留可用不删除，仅为不破坏既有子类。
     */
    @Deprecated(
        message = "ProgressDialog 已被系统标记 deprecated，新代码请使用 CustomProgressDialog",
        replaceWith = ReplaceWith("return false"),
        level = DeprecationLevel.WARNING
    )
    override fun showSystemProgress(): Boolean {
        return false
    }
    /*=======================================UI方法==============================================*/

    /**
     * 显示进度框
     */
    open fun showLoading(msg: String?, cancelEnable: Boolean) {
        loadingDialog.setCancelable(cancelEnable)
        if (loadingDialog is ProgressDialog) {
            (loadingDialog as ProgressDialog).setMessage(msg ?: "")
        }
        loadingDialog.show()
    }

    /**
     * 显示确认弹框
     */
    open fun showConfirmDialog(message: String?, cancelEnable: Boolean) {
        if (message.isNullOrEmpty()) {
            return
        }
        AlertDialog.Builder(mContext).setTitle(getString(R.string.default_dialog_title))
            .setMessage(message)
            .setCancelable(cancelEnable)
            .setPositiveButton(
                getString(R.string.confirm)
            ) { dialog, _ -> dialog.dismiss() }
            .create().show()
    }

    /**
     * 显示确认弹框
     */
    open fun showConfirmDialog(message: String?, listener: DialogInterface.OnClickListener) {
        if (message.isNullOrEmpty()) {
            return
        }
        AlertDialog.Builder(mContext).setTitle(getString(R.string.default_dialog_title))
            .setMessage(message)
            .setPositiveButton(getString(R.string.confirm), listener)
            .create().show()
    }

    /**
     * 隐藏进度框
     */
    open fun hideDialog() {
        dismissLoadingDialogSafely()
    }


    /**
     * 显示Toast
     */
    @SuppressLint("ShowToast")
    open fun showToast(message: CharSequence?) {
        message?.let {
            ToastUtils.showShort(it)
        }
    }

    /**
     * 显示SnackBar
     */
    open fun makeSnackBar(view: View, message: CharSequence) {
        Snackbar.make(view, message, Snackbar.LENGTH_SHORT).show()
    }
}