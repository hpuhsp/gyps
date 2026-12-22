package com.swallow.fly.utils

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Message
import timber.log.Timber
import java.util.LinkedList

/**
 * @Description:
 * @Author: Hsp
 * @Email: 1101121039@qq.com
 * @CreateTime: 2020/9/2 17:40
 * @UpdateRemark: 3.0.0-alpha10：Java → Kotlin（private constructor + companion @JvmStatic getInstance，保留全部方法 ABI）
 */
class AppManager private constructor() {

    @JvmField
    protected val TAG: String = javaClass.simpleName
    private var mApplication: Application? = null

    /**
     * 管理所有存活的 Activity, 容器中的顺序仅仅是 Activity 的创建顺序, 并不能保证和 Activity 任务栈顺序一致
     */
    private var mActivityList: MutableList<Activity>? = null

    /**
     * 当前在前台的 Activity
     */
    private var mCurrentActivity: Activity? = null

    fun init(application: Application): AppManager {
        this.mApplication = application
        return this
    }

    /**
     * 让在栈顶的 [Activity] ,打开指定的 [Activity]
     */
    fun startActivity(intent: Intent) {
        if (getTopActivity() == null) {
            Timber.tag(TAG).w("mCurrentActivity == null when startActivity(Intent)")
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            mApplication?.startActivity(intent)
            return
        }
        getTopActivity()?.startActivity(intent)
    }

    /**
     * 让在栈顶的 [Activity] ,打开指定的 [Activity]
     */
    fun startActivity(activityClass: Class<*>) {
        mApplication?.let { startActivity(Intent(it, activityClass)) }
    }

    /**
     * 释放资源
     */
    fun release() {
        mActivityList?.clear()
        mActivityList = null
        mCurrentActivity = null
        mApplication = null
    }

    /**
     * 将在前台的 [Activity] 赋值给 currentActivity
     */
    fun setCurrentActivity(currentActivity: Activity) {
        this.mCurrentActivity = currentActivity
    }

    /**
     * 获取在前台的 [Activity]（可见状态）
     */
    fun getCurrentActivity(): Activity? {
        return mCurrentActivity
    }

    /**
     * 获取最近启动的一个 [Activity]（不保证前台可见）
     */
    fun getTopActivity(): Activity? {
        if (mActivityList == null) {
            Timber.tag(TAG).w("mActivityList == null when getTopActivity()")
            return null
        }
        val list = mActivityList ?: return null
        return if (list.size > 0) list[list.size - 1] else null
    }

    /**
     * 返回一个存储所有未销毁的 [Activity] 的集合
     */
    fun getActivityList(): MutableList<Activity> {
        if (mActivityList == null) {
            mActivityList = LinkedList()
        }
        return mActivityList ?: LinkedList<Activity>().also { mActivityList = it }
    }

    /**
     * 添加 [Activity] 到集合
     */
    fun addActivity(activity: Activity) {
        synchronized(AppManager::class.java) {
            val activities = getActivityList()
            if (!activities.contains(activity)) {
                activities.add(activity)
            }
        }
    }

    /**
     * 删除集合里的指定的 [Activity] 实例
     */
    fun removeActivity(activity: Activity) {
        if (mActivityList == null) {
            Timber.tag(TAG).w("mActivityList == null when removeActivity(Activity)")
            return
        }
        synchronized(AppManager::class.java) {
            mActivityList?.let { if (it.contains(activity)) it.remove(activity) }
        }
    }

    /**
     * 删除集合里的指定位置的 [Activity]
     */
    fun removeActivity(location: Int): Activity? {
        if (mActivityList == null) {
            Timber.tag(TAG).w("mActivityList == null when removeActivity(int)")
            return null
        }
        synchronized(AppManager::class.java) {
            val list = mActivityList ?: return null
            if (location > 0 && location < list.size) {
                return list.removeAt(location)
            }
        }
        return null
    }

    /**
     * 关闭指定的 [Activity] class 的所有的实例
     */
    fun killActivity(activityClass: Class<*>) {
        if (mActivityList == null) {
            Timber.tag(TAG).w("mActivityList == null when killActivity(Class)")
            return
        }
        synchronized(AppManager::class.java) {
            val iterator = getActivityList().iterator()
            while (iterator.hasNext()) {
                val next = iterator.next()
                if (next.javaClass == activityClass) {
                    iterator.remove()
                    next.finish()
                }
            }
        }
    }

    /**
     * 指定的 [Activity] 实例是否存活
     */
    fun activityInstanceIsLive(activity: Activity): Boolean {
        if (mActivityList == null) {
            Timber.tag(TAG).w("mActivityList == null when activityInstanceIsLive(Activity)")
            return false
        }
        return mActivityList?.contains(activity) ?: false
    }

    /**
     * 指定的 [Activity] class 是否存活(同一个 [Activity] class 可能有多个实例)
     */
    fun activityClassIsLive(activityClass: Class<*>): Boolean {
        if (mActivityList == null) {
            Timber.tag(TAG).w("mActivityList == null when activityClassIsLive(Class)")
            return false
        }
        for (activity in mActivityList ?: emptyList()) {
            if (activity.javaClass == activityClass) {
                return true
            }
        }
        return false
    }

    /**
     * 获取指定 [Activity] class 的实例,没有则返回 null(多个实例时返回最早创建的实例)
     */
    fun findActivity(activityClass: Class<*>): Activity? {
        if (mActivityList == null) {
            Timber.tag(TAG).w("mActivityList == null when findActivity(Class)")
            return null
        }
        for (activity in mActivityList ?: emptyList()) {
            if (activity.javaClass == activityClass) {
                return activity
            }
        }
        return null
    }

    /**
     * 关闭所有 [Activity]
     */
    fun killAll() {
        synchronized(AppManager::class.java) {
            val iterator = getActivityList().iterator()
            while (iterator.hasNext()) {
                val next = iterator.next()
                iterator.remove()
                next.finish()
            }
        }
    }

    /**
     * 关闭所有 [Activity],排除指定的 [Activity]
     */
    fun killAll(vararg excludeActivityClasses: Class<*>) {
        val excludeList = excludeActivityClasses.toList()
        synchronized(AppManager::class.java) {
            val iterator = getActivityList().iterator()
            while (iterator.hasNext()) {
                val next = iterator.next()
                if (excludeList.contains(next.javaClass)) {
                    continue
                }
                iterator.remove()
                next.finish()
            }
        }
    }

    /**
     * 关闭所有 [Activity],排除指定的 [Activity]
     */
    fun killAll(vararg excludeActivityName: String) {
        val excludeList = excludeActivityName.toList()
        synchronized(AppManager::class.java) {
            val iterator = getActivityList().iterator()
            while (iterator.hasNext()) {
                val next = iterator.next()
                if (excludeList.contains(next.javaClass.name)) {
                    continue
                }
                iterator.remove()
                next.finish()
            }
        }
    }

    /**
     * 退出应用程序
     */
    fun appExit() {
        try {
            killAll()
            android.os.Process.killProcess(android.os.Process.myPid())
            System.exit(0)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * 彻底杀掉App的相关进程
     */
    fun killAppProcess() {
        val activityManager = mApplication?.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val processList = activityManager?.runningAppProcesses ?: emptyList()
        for (runningAppProcessInfo in processList) {
            if (runningAppProcessInfo.pid != android.os.Process.myPid()) {
                android.os.Process.killProcess(runningAppProcessInfo.pid)
            }
        }
        android.os.Process.killProcess(android.os.Process.myPid())
        System.exit(0)
    }

    @Deprecated("历史回调接口，保留 ABI 兼容；4.0 移除")
    interface HandleListener {
        fun handleMessage(appManager: AppManager, message: Message)
    }

    companion object {
        const val IS_NOT_ADD_ACTIVITY_LIST = "is_not_add_activity_list"

        @Volatile
        private var sAppManager: AppManager? = null

        @JvmStatic
        fun getInstance(): AppManager {
            sAppManager?.let { return it }
            return synchronized(AppManager::class.java) {
                sAppManager ?: AppManager().also { sAppManager = it }
            }
        }
    }
}
