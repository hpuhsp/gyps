package com.swallow.fly.db

import com.google.gson.GsonBuilder
import com.swallow.fly.db.bean.AppCacheEntity
import com.swallow.fly.utils.SingletonHolderSingleArg
import javax.inject.Inject
import javax.inject.Singleton


/**
 * @Description:
 * @Author:   Hsp
 * @Email:    1101121039@qq.com
 * @CreateTime:     2021/3/19 17:38
 * @UpdateRemark:   3.0.0-alpha06：消除 !!、同步方法标记 @Deprecated（保留 ABI），推荐 suspend 版本
 */
@Singleton
class AppDataBaseManager @Inject constructor(val database: AppDataBase) {
    private val repository = database.getAppCacheDao()

    /**
     * 设置缓存
     *
     * @param key
     * @param jsonData
     */
    @Deprecated("3.0.0-alpha06：同步方法将在 4.0 移除，请使用 suspend saveSuspend(...)")
    fun save(cacheId: Int, key: String, jsonData: String) {
        repository.insert(AppCacheEntity(cacheId, key, jsonData, System.currentTimeMillis()))
    }

    @Deprecated("3.0.0-alpha06：同步方法将在 4.0 移除，请使用 suspend saveSuspend(...)")
    fun save(cacheId: Int, key: String, item: Any): Long {
        return repository.insert(
            AppCacheEntity(
                cacheId,
                key,
                toJson(item),
                System.currentTimeMillis()
            )
        )
    }

    @Deprecated("3.0.0-alpha06：同步方法将在 4.0 移除，请使用 suspend getSuspend(...)")
    fun get(key: String): String {
        return repository.loadCacheSync(key)?.jsonData ?: ""
    }

    @Deprecated("3.0.0-alpha06：同步方法将在 4.0 移除，请使用 suspend getSuspend(...)")
    fun <T> get(key: String, classOfT: Class<T>): T? {
        val json = repository.loadCacheSync(key)?.jsonData
        return if (!json.isNullOrEmpty()) toObject(json, classOfT) else null
    }

    /**
     * 删除
     *
     * @param key
     */
    @Deprecated("3.0.0-alpha06：同步方法将在 4.0 移除，请使用 suspend deleteSuspend(...)")
    fun delete(key: String) {
        val cacheEntity = repository.loadCacheSync(key)
        if (cacheEntity != null) {
            repository.deleteCaches(cacheEntity)
        }
    }

    //=================================== Phase 3：协程（suspend）双轨 ===================================//
    // 原有同步 save/get/delete 完整保留（不套 runBlocking），新代码用下面这组 suspend 方法。

    suspend fun saveSuspend(cacheId: Int, key: String, jsonData: String) {
        repository.insertSuspend(
            AppCacheEntity(cacheId, key, jsonData, System.currentTimeMillis())
        )
    }

    suspend fun saveSuspend(cacheId: Int, key: String, item: Any): Long {
        return repository.insertSuspend(
            AppCacheEntity(
                cacheId,
                key,
                toJson(item),
                System.currentTimeMillis()
            )
        )
    }

    suspend fun getSuspend(key: String): String {
        return repository.loadCacheSuspend(key)?.jsonData ?: ""
    }

    suspend fun <T> getSuspend(key: String, classOfT: Class<T>): T? {
        val json = repository.loadCacheSuspend(key)?.jsonData
        return if (!json.isNullOrEmpty()) toObject(json, classOfT) else null
    }

    suspend fun deleteSuspend(key: String) {
        val cacheEntity = repository.loadCacheSuspend(key)
        if (cacheEntity != null) {
            repository.deleteCachesSuspend(cacheEntity)
        }
    }

    private val convert = GsonBuilder().disableHtmlEscaping().create()

    private fun toJson(o: Any): String {
        return convert.toJson(o)
    }

    private fun <T> toObject(json: String, classOfT: Class<T>): T {
        return convert.fromJson(json, classOfT)
    }

    fun <T> toList(json: String, clazz: Class<out Array<T>>): MutableList<Array<T>> {
        val array: Array<T> = convert.fromJson(json, clazz)
        return mutableListOf(array)
    }

    @Deprecated("请通过 Hilt @Inject 获取单例，避免绕过 Hilt 图产生第二实例；4.0 移除")
    companion object :
        SingletonHolderSingleArg<AppDataBaseManager, AppDataBase>(::AppDataBaseManager)
}
