package com.swallow.fly.storage

import android.content.Context
import android.content.SharedPreferences
import com.swallow.fly.base.app.config.FoundationConfig
import com.tencent.mmkv.MMKV

/**
 * @Description: KV 工厂（Facade）：调用方只关心「给我一个 spName 对应的 SharedPreferences」，
 *               内部按 [com.swallow.fly.base.app.config.FoundationConfig.kvBackend]（3.0.0-alpha04 起唯一真源，
 *               旧 `storage.FoundationConfig` 已 @Deprecated 并委托到此）决定返回 MMKV 适配器还是旧 SP。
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
                    // attachBaseContext 阶段 applicationContext 可能为 null；非空时优先用
                    // Application Context（避免持有 Activity/Base Context 泄漏），否则退回传入 context。
                    val appContext = context.applicationContext ?: context
                    MMKV.initialize(appContext)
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

    /**
     * 取某个命名空间的 [KVStore]（策略对象，供新代码直接使用）。
     *
     * **不镜像旧 SP**：返回的是纯 [MmkvKVStore]（或回滚时的 [SpKVStore]），写只落到一个后端。
     * 需要「回滚到旧版本后数据还在」的旧命名空间请用 [sharedPreferences]（适配器带镜像双写）；
     * 新命名空间建议用本方法，避免无谓的 XML 双写。
     */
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

    /**
     * 取某个命名空间的异步 KV（DataStore 渐进接口的过渡实现，委托 [kvStore]）。
     *
     * **同样不镜像旧 SP**，回滚边界与 [kvStore] 一致：切回 `LEGACY_SP_ONLY` 后请自行从旧 SP 迁移
     * （或改用 [sharedPreferences] 走适配器的导入流程）。
     */
    fun asyncStore(context: Context, spName: String): AsyncKeyValueStore =
        BlockingAsyncKeyValueStore(kvStore(context, spName))
}
