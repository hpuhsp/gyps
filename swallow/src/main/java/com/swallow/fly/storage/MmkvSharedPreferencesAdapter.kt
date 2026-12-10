package com.swallow.fly.storage

import android.content.SharedPreferences

/**
 * @Description: [SharedPreferences] 的 MMKV 适配器（Adapter 模式 + 镜像双写）。
 *
 * 行为：
 * 1. **首次导入**：构造时若 MMKV 中没有 `__mmkv_migrated_v1__` 标记，把旧 SP 的全量数据按类型写进 MMKV
 *    （失败则保留旧 SP 读路径，不影响启动）。
 * 2. **读**：优先 MMKV；MMKV 无该 key 时回落旧 SP（覆盖迁移瞬间的冷启动）。
 * 3. **写**：MMKV 主写 + 旧 SP 镜像双写（`apply()`），保证回滚到旧版本时数据仍在。
 * 4. **`getAll()`**：由 `backend.allKeys()` 逐 key 组装，**绝不调用 `mmkv.all`**（会抛 `UnsupportedOperationException`）。
 *
 * 该类的后端通过构造参数注入（默认 [MmkvKVStore]），因此可以在纯 JVM 单测里用假实现验证双写/幂等/回滚。
 */
class MmkvSharedPreferencesAdapter @JvmOverloads constructor(
    private val spName: String,
    private val legacySp: SharedPreferences,
    private val backend: KVStore = MmkvKVStore(spName)
) : SharedPreferences {

    init {
        migrateIfNeeded()
    }

    private fun migrateIfNeeded() {
        if (!FoundationConfig.migrateFromSp) return
        if (safeContains(MIGRATION_FLAG)) return
        try {
            legacySp.all.forEach { (key, value) ->
                when (value) {
                    is String -> backend.putString(key, value)
                    is Int -> backend.putInt(key, value)
                    is Long -> backend.putLong(key, value)
                    is Float -> backend.putFloat(key, value)
                    is Boolean -> backend.putBoolean(key, value)
                    is Set<*> -> {
                        @Suppress("UNCHECKED_CAST")
                        backend.putStringSet(key, value as Set<String>)
                    }
                    else -> Unit
                }
            }
            backend.putBoolean(MIGRATION_FLAG, true)
        } catch (_: Throwable) {
            // 迁移失败不阻断启动：读路径会自动回落 legacySp
        }
    }

    private fun safeContains(key: String): Boolean = try {
        backend.contains(key)
    } catch (_: Throwable) {
        false
    }

    override fun getAll(): MutableMap<String, *> {
        val result = LinkedHashMap<String, Any?>()
        val legacyAll = legacySp.all
        try {
            backend.allKeys().forEach { key ->
                if (key == MIGRATION_FLAG) return@forEach
                result[key] = readByLegacyType(key, legacyAll[key])
            }
        } catch (_: Throwable) {
            // 后端不可用时退回纯 SP 视图
        }
        legacyAll.forEach { (k, v) -> if (!result.containsKey(k)) result[k] = v }
        return result
    }

    /** 用旧 SP 里记录的类型从 backend 读值；旧 SP 没有该 key 时按字符串尝试。 */
    private fun readByLegacyType(key: String, legacyValue: Any?): Any? = when (legacyValue) {
        is String -> backend.getString(key, legacyValue)
        is Int -> backend.getInt(key, legacyValue)
        is Long -> backend.getLong(key, legacyValue)
        is Float -> backend.getFloat(key, legacyValue)
        is Boolean -> backend.getBoolean(key, legacyValue)
        is Set<*> -> {
            @Suppress("UNCHECKED_CAST")
            backend.getStringSet(key, legacyValue as Set<String>)
        }
        else -> backend.getString(key, "")
    }

    override fun getString(key: String, defValue: String?): String? =
        if (safeContains(key)) backend.getString(key, defValue ?: "") else legacySp.getString(key, defValue)

    override fun getStringSet(key: String, defValues: MutableSet<String>?): MutableSet<String>? =
        if (safeContains(key)) {
            backend.getStringSet(key, defValues ?: emptySet()).toMutableSet()
        } else {
            legacySp.getStringSet(key, defValues)
        }

    override fun getInt(key: String, defValue: Int): Int =
        if (safeContains(key)) backend.getInt(key, defValue) else legacySp.getInt(key, defValue)

    override fun getLong(key: String, defValue: Long): Long =
        if (safeContains(key)) backend.getLong(key, defValue) else legacySp.getLong(key, defValue)

    override fun getFloat(key: String, defValue: Float): Float =
        if (safeContains(key)) backend.getFloat(key, defValue) else legacySp.getFloat(key, defValue)

    override fun getBoolean(key: String, defValue: Boolean): Boolean =
        if (safeContains(key)) backend.getBoolean(key, defValue) else legacySp.getBoolean(key, defValue)

    override fun contains(key: String): Boolean = safeContains(key) || legacySp.contains(key)

    override fun edit(): SharedPreferences.Editor = Editor()

    override fun registerOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?
    ) {
        legacySp.registerOnSharedPreferenceChangeListener(listener)
    }

    override fun unregisterOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?
    ) {
        legacySp.unregisterOnSharedPreferenceChangeListener(listener)
    }

    /**
     * Editor：写入时先记在内存，`apply()` / `commit()` 时 MMKV 主写 + 旧 SP 镜像双写。
     */
    private inner class Editor : SharedPreferences.Editor {

        private val ops = LinkedHashMap<String, Any?>()
        private val removals = LinkedHashSet<String>()
        private var clearAll = false

        override fun putString(key: String, value: String?): SharedPreferences.Editor = put(key, value)

        override fun putStringSet(key: String, values: MutableSet<String>?): SharedPreferences.Editor =
            put(key, values?.toSet())

        override fun putInt(key: String, value: Int): SharedPreferences.Editor = put(key, value)

        override fun putLong(key: String, value: Long): SharedPreferences.Editor = put(key, value)

        override fun putFloat(key: String, value: Float): SharedPreferences.Editor = put(key, value)

        override fun putBoolean(key: String, value: Boolean): SharedPreferences.Editor = put(key, value)

        private fun put(key: String, value: Any?): SharedPreferences.Editor {
            removals.remove(key)
            ops[key] = value
            return this
        }

        override fun remove(key: String): SharedPreferences.Editor {
            ops.remove(key)
            removals.add(key)
            return this
        }

        override fun clear(): SharedPreferences.Editor {
            clearAll = true
            ops.clear()
            removals.clear()
            return this
        }

        override fun commit(): Boolean {
            val legacyEditor = legacySp.edit()
            try {
                if (clearAll) {
                    backend.clear()
                    legacyEditor.clear()
                }
                ops.forEach { (key, value) ->
                    applyToBackend(key, value)
                    applyToLegacy(legacyEditor, key, value)
                }
                removals.forEach { key ->
                    backend.remove(key)
                    legacyEditor.remove(key)
                }
            } catch (_: Throwable) {
                // backend 异常时至少保证旧 SP 写入（回滚路径可用）
            }
            return legacyEditor.commit()
        }

        override fun apply() {
            val legacyEditor = legacySp.edit()
            try {
                if (clearAll) {
                    backend.clear()
                    legacyEditor.clear()
                }
                ops.forEach { (key, value) ->
                    applyToBackend(key, value)
                    applyToLegacy(legacyEditor, key, value)
                }
                removals.forEach { key ->
                    backend.remove(key)
                    legacyEditor.remove(key)
                }
            } catch (_: Throwable) {
                // 同上：不阻断旧 SP 写入
            }
            legacyEditor.apply()
        }

        private fun applyToBackend(key: String, value: Any?) {
            when (value) {
                null -> backend.remove(key)
                is String -> backend.putString(key, value)
                is Int -> backend.putInt(key, value)
                is Long -> backend.putLong(key, value)
                is Float -> backend.putFloat(key, value)
                is Boolean -> backend.putBoolean(key, value)
                is Set<*> -> {
                    @Suppress("UNCHECKED_CAST")
                    backend.putStringSet(key, value as Set<String>)
                }
            }
        }

        private fun applyToLegacy(editor: SharedPreferences.Editor, key: String, value: Any?) {
            when (value) {
                null -> editor.remove(key)
                is String -> editor.putString(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is Float -> editor.putFloat(key, value)
                is Boolean -> editor.putBoolean(key, value)
                is Set<*> -> {
                    @Suppress("UNCHECKED_CAST")
                    editor.putStringSet(key, (value as Set<String>).toMutableSet())
                }
            }
        }
    }

    companion object {
        /** 一次性迁移完成标记（同时用于幂等判断） */
        const val MIGRATION_FLAG = "__mmkv_migrated_v1__"
    }
}
