package com.swallow.fly.db.dao

import androidx.lifecycle.LiveData
import androidx.room.*
import com.swallow.fly.db.bean.AppCacheEntity


/**
 * @Description:
 * @Author:   Hsp
 * @Email:    1101121039@qq.com
 * @CreateTime:     2020/8/28 14:38
 * @UpdateRemark:   更新说明：
 */
@Dao
interface AppCacheDao {

    @Query("SELECT * FROM app_cache WHERE cache_key = :key")
    fun loadCache(key: String): LiveData<AppCacheEntity>?

    @Query("SELECT * FROM app_cache WHERE cache_key = :key")
    fun loadCacheSync(key: String): AppCacheEntity?

    /**
     * 插入操作
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(itemEntry: AppCacheEntity): Long

    /**
     * 删除操作
     */
    @Delete
    fun deleteCaches(vararg cacheEntities: AppCacheEntity?)

    //=================================== Phase 3：协程（suspend）双轨 ===================================//
    // 原同步方法完整保留（调用方零改动）；新代码请用 suspend 版本，避免主线程 IO。

    @Query("SELECT * FROM app_cache WHERE cache_key = :key")
    suspend fun loadCacheSuspend(key: String): AppCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSuspend(itemEntry: AppCacheEntity): Long

    @Delete
    suspend fun deleteCachesSuspend(vararg cacheEntities: AppCacheEntity?)
}
