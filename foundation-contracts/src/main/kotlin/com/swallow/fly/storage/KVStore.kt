package com.swallow.fly.storage

/**
 * @Description: KV 存储策略接口（Strategy）。
 *               [SpKVStore] 适配旧 SharedPreferences，[MmkvKVStore] 适配 MMKV，
 *               [MmkvSharedPreferencesAdapter] 把两者组合成双写门面。
 *               新增实现（如 DataStore）只需实现本接口，调用方不改。
 */
interface KVStore {

    fun getString(key: String, defaultValue: String): String

    fun getInt(key: String, defaultValue: Int): Int

    fun getLong(key: String, defaultValue: Long): Long

    fun getFloat(key: String, defaultValue: Float): Float

    fun getBoolean(key: String, defaultValue: Boolean): Boolean

    fun getStringSet(key: String, defaultValue: Set<String>): Set<String>

    fun putString(key: String, value: String)

    fun putInt(key: String, value: Int)

    fun putLong(key: String, value: Long)

    fun putFloat(key: String, value: Float)

    fun putBoolean(key: String, value: Boolean)

    fun putStringSet(key: String, value: Set<String>)

    fun remove(key: String)

    fun clear()

    fun contains(key: String): Boolean

    fun allKeys(): Set<String>
}

/**
 * 可选能力：能报出某个键在 backend 里的运行时类型（`String` / `Int` / `Long` / `Float` / `Boolean` / `StringSet`）。
 * [MmkvSharedPreferencesAdapter.getAll] 用它在旧 SP 没有该键时按真实类型读，避免非 String 键退化成 ""。
 */
interface KVStoreTypeProbe {
    fun typeOf(key: String): String?
}
