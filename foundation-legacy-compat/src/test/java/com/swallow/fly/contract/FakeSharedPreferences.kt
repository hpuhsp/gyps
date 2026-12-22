package com.swallow.fly.contract

import android.content.SharedPreferences
import java.util.LinkedHashMap
import java.util.LinkedHashSet

/**
 * 纯 JVM 的内存版 [SharedPreferences]，用于验证 KV 适配器而不依赖 Robolectric/真机。
 */
class FakeSharedPreferences : SharedPreferences {

    val map: MutableMap<String, Any?> = LinkedHashMap()

    override fun getAll(): MutableMap<String, *> = LinkedHashMap(map)

    override fun getString(key: String, defValue: String?): String? =
        map[key] as? String ?: defValue

    override fun getStringSet(key: String, defValues: MutableSet<String>?): MutableSet<String>? {
        @Suppress("UNCHECKED_CAST")
        val v = map[key] as? Set<String>
        return v?.toMutableSet() ?: defValues
    }

    override fun getInt(key: String, defValue: Int): Int = map[key] as? Int ?: defValue

    override fun getLong(key: String, defValue: Long): Long = map[key] as? Long ?: defValue

    override fun getFloat(key: String, defValue: Float): Float = map[key] as? Float ?: defValue

    override fun getBoolean(key: String, defValue: Boolean): Boolean = map[key] as? Boolean ?: defValue

    override fun contains(key: String): Boolean = map.containsKey(key)

    override fun edit(): SharedPreferences.Editor = FakeEditor()

    override fun registerOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?
    ) = Unit

    override fun unregisterOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?
    ) = Unit

    private inner class FakeEditor : SharedPreferences.Editor {
        private val pending = LinkedHashMap<String, Any?>()
        private val removed = LinkedHashSet<String>()
        private var cleared = false

        override fun putString(key: String, value: String?) = applyPut(key, value)
        override fun putStringSet(key: String, values: MutableSet<String>?) = applyPut(key, values?.toSet())
        override fun putInt(key: String, value: Int) = applyPut(key, value)
        override fun putLong(key: String, value: Long) = applyPut(key, value)
        override fun putFloat(key: String, value: Float) = applyPut(key, value)
        override fun putBoolean(key: String, value: Boolean) = applyPut(key, value)

        private fun applyPut(key: String, value: Any?): SharedPreferences.Editor {
            removed.remove(key)
            pending[key] = value
            return this
        }

        override fun remove(key: String): SharedPreferences.Editor {
            pending.remove(key)
            removed.add(key)
            return this
        }

        override fun clear(): SharedPreferences.Editor {
            cleared = true
            pending.clear()
            removed.clear()
            return this
        }

        override fun commit(): Boolean {
            applyInternal(); return true
        }

        override fun apply() = applyInternal()

        private fun applyInternal() {
            if (cleared) map.clear()
            pending.forEach { (k, v) -> map[k] = v }
            removed.forEach { map.remove(it) }
        }
    }
}
