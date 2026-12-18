package com.swallow.fly.storage

/**
 * @Description: 异步 KV 契约（DataStore 渐进接口）。
 *               新代码（协程 / Flow）面向本接口，旧代码继续用 [KVStore] / SharedPreferences；
 *               当前提供基于 [KVStore] 的默认实现 [BlockingAsyncKeyValueStore]，
 *               后续接入 Jetpack DataStore 时新增实现即可，不动调用方。
 */
interface AsyncKeyValueStore {

    suspend fun getString(key: String, defaultValue: String): String

    suspend fun putString(key: String, value: String)

    suspend fun remove(key: String)

    suspend fun clear()
}

/**
 * 过渡实现：把同步 [KVStore] 包成挂起 API，调用方在 IO 调度器上执行即可。
 */
class BlockingAsyncKeyValueStore(private val delegate: KVStore) : AsyncKeyValueStore {

    override suspend fun getString(key: String, defaultValue: String): String =
        delegate.getString(key, defaultValue)

    override suspend fun putString(key: String, value: String) = delegate.putString(key, value)

    override suspend fun remove(key: String) = delegate.remove(key)

    override suspend fun clear() = delegate.clear()
}
