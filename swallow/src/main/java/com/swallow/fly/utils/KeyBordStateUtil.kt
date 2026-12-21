package com.swallow.fly.utils

import android.R
import android.app.Activity
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver.OnGlobalLayoutListener

/**
 * @Description:
 * @Author:   Hsp
 * @Email:    1101121039@qq.com
 * @CreateTime:     2020/9/2 17:00
 * @UpdateRemark:   3.0.0-alpha06：消除 !! 强解包
 */
class KeyBordStateUtil {
    private var listener: OnKeyBordStateListener? = null
    private var rootLayout: View? = null
    private var mVisibleHeight = 0
    private var mFirstVisibleHeight = 0

    constructor(context: Activity) {
        rootLayout = (context.findViewById<View>(R.id.content) as ViewGroup).getChildAt(0)
        rootLayout?.viewTreeObserver?.addOnGlobalLayoutListener(mOnGlobalLayoutListener)
    }

    private val mOnGlobalLayoutListener: OnGlobalLayoutListener? =
        OnGlobalLayoutListener { calKeyBordState() }

    private fun calKeyBordState() {
        val root = rootLayout ?: return
        val r = Rect()
        root.getWindowVisibleDisplayFrame(r)
        val visibleHeight = r.height()
        if (mVisibleHeight == 0) {
            mVisibleHeight = visibleHeight
            mFirstVisibleHeight = visibleHeight
            return
        }
        if (mVisibleHeight == visibleHeight) {
            return
        }
        mVisibleHeight = visibleHeight
        val mIsKeyboardShow: Boolean = mVisibleHeight < mFirstVisibleHeight
        val currentListener = listener
        if (mIsKeyboardShow) {
            //键盘高度
            val keyboardHeight: Int = Math.abs(mVisibleHeight - mFirstVisibleHeight)
            currentListener?.onSoftKeyBoardShow(keyboardHeight)
        } else {
            currentListener?.onSoftKeyBoardHide()
        }
    }

    fun addOnKeyBordStateListener(listener: OnKeyBordStateListener?) {
        this.listener = listener
    }

    fun removeOnKeyBordStateListener() {
        val root = rootLayout
        val layoutListener = mOnGlobalLayoutListener
        if (root != null && layoutListener != null) {
            root.viewTreeObserver.removeOnGlobalLayoutListener(layoutListener)
        }
        listener = null
    }

    interface OnKeyBordStateListener {
        /**
         * 键盘显示
         *
         * @param keyboardHeight
         */
        fun onSoftKeyBoardShow(keyboardHeight: Int)

        /**
         * 键盘隐藏
         */
        fun onSoftKeyBoardHide()
    }
}
