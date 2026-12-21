package com.swallow.fly.storage

import com.swallow.fly.base.app.config.FoundationConfig as AppFoundationConfig
import com.tencent.mmkv.MMKV

/**
 * @Description: [KVStore] 的 MMKV 实现。
 *               严格按 spName 一对一隔离：`MMKV.mmkvWithID(spName, SINGLE_PROCESS_MODE)`，
 *               禁止使用 `MMKV.defaultMMKV()`（会把所有命名空间混到一个文件）。
 */
class MmkvKVStore(private val spName: String) : KVStore, KVStoreTypeProbe {

    private val mmkv: MMKV by lazy {
        require(MMKV.getRootDir().isNullOrEmpty().not()) {
            "MMKV 未初始化，请在 Application.attachBaseContext 或 KVStoreFactory.ensureInitialized 中初始化"
        }
        // 3.0.0-alpha06：支持配置项切换多进程模式；默认仍为 SINGLE_PROCESS_MODE 保兼容
        val mode = if (AppFoundationConfig.kvMultiProcess) {
            MMKV.MULTI_PROCESS_MODE
        } else {
            MMKV.SINGLE_PROCESS_MODE
        }
        MMKV.mmkvWithID(spName, mode)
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
        markType(key, CODE_STRING)
    }

    override fun putInt(key: String, value: Int) {
        mmkv.encode(key, value)
        markType(key, CODE_INT)
    }

    override fun putLong(key: String, value: Long) {
        mmkv.encode(key, value)
        markType(key, CODE_LONG)
    }

    override fun putFloat(key: String, value: Float) {
        mmkv.encode(key, value)
        markType(key, CODE_FLOAT)
    }

    override fun putBoolean(key: String, value: Boolean) {
        mmkv.encode(key, value)
        markType(key, CODE_BOOLEAN)
    }

    override fun putStringSet(key: String, value: Set<String>) {
        mmkv.encode(key, value.toMutableSet())
        markType(key, CODE_STRING_SET)
    }

    override fun remove(key: String) {
        mmkv.removeValueForKey(key)
        mmkv.removeValueForKey(typeKey(key))
    }

    override fun clear() {
        mmkv.clearAll()
    }

    override fun contains(key: String): Boolean = mmkv.containsKey(key)

    override fun allKeys(): Set<String> =
        mmkv.allKeys()?.filterNot { it.startsWith(TYPE_PREFIX) }?.toSet() ?: emptySet()

    /**
     * 类型探测：MMKV 2.2.4 没有 `getValueType`，因此写入时同时记录一个类型标记键
     * （`__mmkv_type__::<key>`），探测时读标记。标记键不会出现在 [allKeys] 结果里。
     * 早期写入（无标记）返回 null，调用方按字符串回落。
     */
    override fun typeOf(key: String): String? = try {
        when (mmkv.decodeString(typeKey(key), null)) {
            CODE_STRING -> MmkvSharedPreferencesAdapter.TYPE_STRING
            CODE_INT -> MmkvSharedPreferencesAdapter.TYPE_INT
            CODE_LONG -> MmkvSharedPreferencesAdapter.TYPE_LONG
            CODE_FLOAT -> MmkvSharedPreferencesAdapter.TYPE_FLOAT
            CODE_BOOLEAN -> MmkvSharedPreferencesAdapter.TYPE_BOOLEAN
            CODE_STRING_SET -> MmkvSharedPreferencesAdapter.TYPE_STRING_SET
            else -> null
        }
    } catch (_: Exception) {
        null
    }

    private fun typeKey(key: String) = "$TYPE_PREFIX$key"

    private fun markType(key: String, code: String) {
        mmkv.encode(typeKey(key), code)
    }

    private companion object {
        const val TYPE_PREFIX = "__mmkv_type__::"
        const val CODE_STRING = "s"
        const val CODE_INT = "i"
        const val CODE_LONG = "l"
        const val CODE_FLOAT = "f"
        const val CODE_BOOLEAN = "b"
        const val CODE_STRING_SET = "set"
    }
}
