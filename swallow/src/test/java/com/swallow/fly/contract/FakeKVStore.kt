package com.swallow.fly.contract

import com.swallow.fly.storage.KVStore

/**
 * 纯 JVM 的 [KVStore] 假实现（替代 MMKV 原生库），用于适配器行为测试。
 */
class FakeKVStore : KVStore {

    val map: MutableMap<String, Any?> = LinkedHashMap()

    override fun getString(key: String, defaultValue: String): String = map[key] as? String ?: defaultValue

    override fun getInt(key: String, defaultValue: Int): Int = map[key] as? Int ?: defaultValue

    override fun getLong(key: String, defaultValue: Long): Long = map[key] as? Long ?: defaultValue

    override fun getFloat(key: String, defaultValue: Float): Float = map[key] as? Float ?: defaultValue

    override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
        map[key] as? Boolean ?: defaultValue

    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String, defaultValue: Set<String>): Set<String> =
        (map[key] as? Set<String>) ?: defaultValue

    override fun putString(key: String, value: String) { map[key] = value }

    override fun putInt(key: String, value: Int) { map[key] = value }

    override fun putLong(key: String, value: Long) { map[key] = value }

    override fun putFloat(key: String, value: Float) { map[key] = value }

    override fun putBoolean(key: String, value: Boolean) { map[key] = value }

    override fun putStringSet(key: String, value: Set<String>) { map[key] = value }

    override fun remove(key: String) { map.remove(key) }

    override fun clear() { map.clear() }

    override fun contains(key: String): Boolean = map.containsKey(key)

    override fun allKeys(): Set<String> = map.keys.toSet()
}
