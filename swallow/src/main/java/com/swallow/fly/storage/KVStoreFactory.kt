package com.swallow.fly.storage

import android.content.Context
import android.content.SharedPreferences
import com.tencent.mmkv.MMKV

/**
 * @Description: KV 工厂（Facade）：调用方只关心「给我一个 spName 对应的 SharedPreferences」，
 *               内部按 [FoundationConfig.kvBackend] 决定返回 MMKV 适配器还是旧 SP。
 *
 *               MMKV 初始化在此做幂等保护：即使宿主 Application 没有继承 gyps 的 BaseApplication，
 *               首次拿 KV 时也会自动初始化，避免 `Hilt_MyApplication.hiltInternalInject()` 早于
 *               `super.onCreate()` 触发 `MMKV.getRootDir() == null` 崩溃。
 */
object KVStoreFactory {

    /** 幂等初始化 MMKV（可在任意线程调用，重复调用无副作用） */
    fun ensureInitialized(context: Context) {
        if (MMKV.getRootDir().isNullOrEmpty()) {
            synchronized(this) {
                if (MMKV.getRootDir().isNullOrEmpty()) {
                    MMKV.initialize(context.applicationContext)
                }
            }
        }
    }

    /**
     * 取某个命名空间的 [SharedPreferences]。
     * - [FoundationConfig.KvBackend.MMKV_DUAL_WRITE]：返回 MMKV 适配器（首次自动导入旧 SP + 镜像双写）
     * - [FoundationConfig.KvBackend.LEGACY_SP_ONLY]：直接返回旧 SP（回滚开关）
     */
    fun sharedPreferences(context: Context, spName: String): SharedPreferences {
        val legacy = context.getSharedPreferences(spName, Context.MODE_PRIVATE)
        return when (FoundationConfig.kvBackend) {
            FoundationConfig.KvBackend.LEGACY_SP_ONLY -> legacy
            FoundationConfig.KvBackend.MMKV_DUAL_WRITE -> {
                ensureInitialized(context)
                MmkvSharedPreferencesAdapter(spName, legacy)
            }
        }
    }

    /** 取某个命名空间的 [KVStore]（策略对象，供新代码直接使用） */
    fun kvStore(context: Context, spName: String): KVStore {
        val legacy = context.getSharedPreferences(spName, Context.MODE_PRIVATE)
        return when (FoundationConfig.kvBackend) {
            FoundationConfig.KvBackend.LEGACY_SP_ONLY -> SpKVStore(legacy)
            FoundationConfig.KvBackend.MMKV_DUAL_WRITE -> {
                ensureInitialized(context)
                MmkvKVStore(spName)
            }
        }
    }

    /** 取某个命名空间的异步 KV（DataStore 渐进接口的过渡实现） */
    fun asyncStore(context: Context, spName: String): AsyncKeyValueStore =
        BlockingAsyncKeyValueStore(kvStore(context, spName))
}
