package com.swallow.fly.storage

import android.content.SharedPreferences
import com.swallow.fly.base.app.config.FoundationConfig as AppFoundationConfig

/**
 * @Description: [SharedPreferences] 的 MMKV 适配器（Adapter 模式 + 镜像双写）。
 *
 * 行为：
 * 1. **首次导入**：构造时若 MMKV 中没有 `__mmkv_migrated_v1__` 标记，把旧 SP 的全量数据按类型写进 MMKV，
 *    写完**逐键回读比对**，一致才写标记（不一致就不写标记，下次启动重新导入，读路径仍回落旧 SP）。
 * 2. **读**：优先 MMKV；MMKV 无该 key 时回落旧 SP（覆盖迁移瞬间的冷启动）。
 * 3. **写**：旧 SP 镜像 + MMKV 主写，**逐键独立 try/catch**：某个键的 backend 写失败不会影响后续键的镜像落盘。
 * 4. **`getAll()`**：由 `backend.allKeys()` 逐 key 组装，**绝不调用 `mmkv.all`**（会抛 `UnsupportedOperationException`）；
 *    legacy 有该键时按其类型读，legacy 缺失时按 backend 运行时类型分派。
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
        if (!AppFoundationConfig.migrateFromSp) return
        if (safeContains(MIGRATION_FLAG)) return
        try {
            val legacyAll = legacySp.all
            // 3.0.0-alpha06：快速空判断，避免无旧数据时仍走逐键回读校验
            if (legacyAll.isEmpty()) {
                backend.putBoolean(MIGRATION_FLAG, true)
                return
            }
            // 单键写入失败不阻断其余键；所有 key 回读一致才写迁移完成标记
            legacyAll.forEach { (key, value) ->
                try {
                    writeToBackend(key, value)
                } catch (_: Exception) {
                    // 单键失败：保持未迁移标记，下次启动重试
                }
            }
            val verified = legacyAll.all { (key, value) -> backendMatches(key, value) }
            if (verified) backend.putBoolean(MIGRATION_FLAG, true)
        } catch (_: Exception) {
            // 迁移失败不阻断启动：读路径会自动回落 legacySp
        }
    }

    /** 迁移回读比对：用不可能与真实值相等的默认值探测 backend 中该键的真实值。 */
    private fun backendMatches(key: String, value: Any?): Boolean = try {
        when (value) {
            is String -> backend.getString(key, SENTINEL_STRING) == value
            is Int -> backend.getInt(key, Int.MIN_VALUE) == value
            is Long -> backend.getLong(key, Long.MIN_VALUE) == value
            is Float -> backend.getFloat(key, Float.NaN) == value
            is Boolean -> backend.getBoolean(key, !value) == value
            is Set<*> -> backend.getStringSet(key, emptySet()) == value
            else -> true
        }
    } catch (_: Exception) {
        false
    }

    private fun writeToBackend(key: String, value: Any?) {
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

    private fun safeContains(key: String): Boolean = try {
        backend.contains(key)
    } catch (_: Exception) {
        false
    }

    override fun getAll(): MutableMap<String, *> {
        val result = LinkedHashMap<String, Any?>()
        val legacyAll = legacySp.all
        try {
            backend.allKeys().forEach { key ->
                if (key == MIGRATION_FLAG) return@forEach
                result[key] = readValue(key, legacyAll[key])
            }
        } catch (_: Exception) {
            // 后端不可用时退回纯 SP 视图
        }
        legacyAll.forEach { (k, v) -> if (!result.containsKey(k)) result[k] = v }
        return result
    }

    /**
     * 读值：legacy 有这个键时按 legacy 声明类型读（保持旧调用方拿到的类型）；
     * legacy 缺失（迁移后新增的键）时按 backend 运行时类型安全分派，避免非 String 键退化成 ""。
     */
    private fun readValue(key: String, legacyValue: Any?): Any? = when (legacyValue) {
        is String -> backend.getString(key, legacyValue)
        is Int -> backend.getInt(key, legacyValue)
        is Long -> backend.getLong(key, legacyValue)
        is Float -> backend.getFloat(key, legacyValue)
        is Boolean -> backend.getBoolean(key, legacyValue)
        is Set<*> -> {
            @Suppress("UNCHECKED_CAST")
            backend.getStringSet(key, legacyValue as Set<String>)
        }
        else -> when ((backend as? KVStoreTypeProbe)?.typeOf(key)) {
            TYPE_STRING -> backend.getString(key, "")
            TYPE_INT -> backend.getInt(key, 0)
            TYPE_LONG -> backend.getLong(key, 0L)
            TYPE_FLOAT -> backend.getFloat(key, 0f)
            TYPE_BOOLEAN -> backend.getBoolean(key, false)
            TYPE_STRING_SET -> backend.getStringSet(key, emptySet())
            else -> backend.getString(key, "")
        }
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
            synchronized(this) {
                removals.remove(key)
                ops[key] = value
            }
            return this
        }

        override fun remove(key: String): SharedPreferences.Editor {
            synchronized(this) {
                ops.remove(key)
                removals.add(key)
            }
            return this
        }

        override fun clear(): SharedPreferences.Editor {
            // AOSP 语义：clear() 只是「先清空」的一个标志，不清掉本次已记录的 put / remove
            synchronized(this) { clearAll = true }
            return this
        }

        override fun commit(): Boolean {
            flush()
            return true
        }

        override fun apply() {
            flush()
        }

        /**
         * 清空（若有）→ 逐键「旧 SP 镜像 + MMKV 主写」，每一步单独 try/catch：
         * 单个键在 backend 抛异常时，不会中断其它键的镜像落盘。
         */
        private fun flush() {
            val snapshotOps: Map<String, Any?>
            val snapshotRemovals: Set<String>
            val snapshotClear: Boolean
            synchronized(this) {
                snapshotOps = LinkedHashMap(ops)
                snapshotRemovals = LinkedHashSet(removals)
                snapshotClear = clearAll
            }

            val legacyEditor = legacySp.edit()
            if (snapshotClear) {
                legacyEditor.clear()
                try {
                    backend.clear()
                    // backend.clear() 会连迁移标记一起清掉，立刻补回，避免下次启动重新导入陈旧 XML 覆盖新值
                    backend.putBoolean(MIGRATION_FLAG, true)
                } catch (_: Exception) {
                    // backend 不可用：旧 SP 镜像仍然落盘，回滚路径可用
                }
            }
            snapshotOps.forEach { (key, value) ->
                try {
                    applyToLegacy(legacyEditor, key, value)
                } catch (_: Exception) {
                    // 单键镜像失败不影响其它键
                }
                try {
                    writeToBackend(key, value)
                } catch (_: Exception) {
                    // 单键 backend 失败不影响后续键
                }
            }
            snapshotRemovals.forEach { key ->
                try {
                    legacyEditor.remove(key)
                } catch (_: Exception) {
                    // 同上
                }
                try {
                    backend.remove(key)
                } catch (_: Exception) {
                    // 同上
                }
            }
            try {
                legacyEditor.apply()
            } catch (_: Exception) {
                // 旧 SP 落盘失败也不能让调用方崩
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

        internal const val TYPE_STRING = "String"
        internal const val TYPE_INT = "Int"
        internal const val TYPE_LONG = "Long"
        internal const val TYPE_FLOAT = "Float"
        internal const val TYPE_BOOLEAN = "Boolean"
        internal const val TYPE_STRING_SET = "StringSet"

        private const val SENTINEL_STRING = "\u0000__absent__"
    }
}
