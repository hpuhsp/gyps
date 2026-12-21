package com.swallow.fly.http.manager

import android.app.Application
import android.content.Context
import com.swallow.fly.base.repository.ErrorHandler
import com.swallow.fly.http.ResponseErrorListener
import retrofit2.Retrofit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * @Description:  对网络请求进行进一步封装，简化外部调用逻辑
 * @Author:   Hsp
 * @Email:    1101121039@qq.com
 * @CreateTime:     2020/9/12 11:18
 * @UpdateRemark:   更新说明：
 */
@Singleton
class RepositoryManager @Inject constructor(
    private val application: Application,
    private val retrofit: Retrofit,
    private var errorListener: ResponseErrorListener
) : ErrorHandler, IRepositoryManager {

    override fun <T> obtainRetrofitService(service: Class<T>): T {
        return retrofit.create(service)
    }

    override fun <T> obtainCacheService(cache: Class<T>): T {
        // 3.0.0-alpha06：显式语义，避免 TODO() 抛出含义不明的 NotImplementedError
        throw UnsupportedOperationException(
            "RepositoryManager.obtainCacheService 尚未实现：请使用具体缓存方案（Room / Retrofit / MMKV 等）"
        )
    }

    override fun clearAllCache() {
        // 3.0.0-alpha06：当前 RepositoryManager 不持有内存/磁盘缓存，空实现保留以兼容旧接口调用方
    }

    /**
     * 处理错误
     */
    override fun handleResponseError(cause: Throwable?): Throwable? {
        return errorListener.handleResponseError(cause)
    }

    /**
     * 必要时使用的App上下文对象
     */
    override fun getContext(): Context? {
        return application
    }

}