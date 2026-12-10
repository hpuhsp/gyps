package com.swallow.fly.storage

import com.tencent.mmkv.MMKV

/**
 * @Description: [KVStore] 的 MMKV 实现。
 *               严格按 spName 一对一隔离：`MMKV.mmkvWithID(spName, SINGLE_PROCESS_MODE)`，
 *               禁止使用 `MMKV.defaultMMKV()`（会把所有命名空间混到一个文件）。
 */
class MmkvKVStore(private val spName: String) : KVStore {

    private val mmkv: MMKV by lazy {
        require(MMKV.getRootDir().isNullOrEmpty().not()) {
            "MMKV 未初始化，请在 Application.attachBaseContext 或 KVStoreFactory.ensureInitialized 中初始化"
        }
        MMKV.mmkvWithID(spName, MMKV.SINGLE_PROCESS_MODE)
    }

    override fun getString(key: String, defaultValue: String): String =
        mmkv.decodeString(key, defaultValue) ?: defaultValue

    override fun getInt(key: String, defaultValue: Int): Int = mmkv.decodeInt(key, defaultValue)

    override fun getLong(key: String, defaultValue: Long): Long = mmkv.decodeLong(key, defaultValue)

    override fun getFloat(key: String, defaultValue: Float): Float = mmkv.decodeFloat(key, defaultValue)

    override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
        mmkv.decodeBool(key, defaultValue)

    override fun getStringSet(key: String, defaultValue: Set<String>): Set<String> =
        mmkv.decodeStringSet(key, defaultValue.toMutableSet()) ?: defaultValue

    override fun putString(key: String, value: String) {
        mmkv.encode(key, value)
    }

    override fun putInt(key: String, value: Int) {
        mmkv.encode(key, value)
    }

    override fun putLong(key: String, value: Long) {
        mmkv.encode(key, value)
    }

    override fun putFloat(key: String, value: Float) {
        mmkv.encode(key, value)
    }

    override fun putBoolean(key: String, value: Boolean) {
        mmkv.encode(key, value)
    }

    override fun putStringSet(key: String, value: Set<String>) {
        mmkv.encode(key, value.toMutableSet())
    }

    override fun remove(key: String) {
        mmkv.removeValueForKey(key)
    }

    override fun clear() {
        mmkv.clearAll()
    }

    override fun contains(key: String): Boolean = mmkv.containsKey(key)

    override fun allKeys(): Set<String> = mmkv.allKeys()?.toSet() ?: emptySet()
}
