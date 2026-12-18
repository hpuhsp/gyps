package com.swallow.fly.contract

import com.swallow.fly.storage.AsyncKeyValueStore
import com.swallow.fly.storage.BlockingAsyncKeyValueStore
import com.swallow.fly.base.app.config.FoundationConfig as AppFoundationConfig
import com.swallow.fly.storage.FoundationConfig as LegacyStorageFoundationConfig
import com.swallow.fly.storage.MmkvSharedPreferencesAdapter
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `BlockingAsyncKeyValueStore` 委托行为单测（离线 JVM，无 MMKV 原生依赖）。
 * 同时验证适配器的 AOSP Editor 语义与「clear 后迁移标记复位」。
 */
class AsyncKeyValueStoreContractTest {

    private val originalBackend = AppFoundationConfig.kvBackend

    @After
    fun tearDown() {
        AppFoundationConfig.kvBackend = originalBackend
    }

    @Test
    fun `blocking store delegates get put remove clear`() = runBlocking {
        val fake = FakeKVStore()
        val store: AsyncKeyValueStore = BlockingAsyncKeyValueStore(fake)

        store.putString("token", "abc")
        assertEquals("abc", fake.map["token"])
        assertEquals("abc", store.getString("token", ""))

        store.remove("token")
        assertFalse(fake.map.containsKey("token"))
        assertEquals("fallback", store.getString("token", "fallback"))

        store.putString("k1", "v1")
        store.clear()
        assertTrue(fake.map.isEmpty())
    }

    @Test
    fun `editor clear keeps pending puts and applies them after the clear`() {
        AppFoundationConfig.kvBackend = AppFoundationConfig.KvBackend.MMKV_DUAL_WRITE
        val legacy = FakeSharedPreferences()
        legacy.edit().putString("old", "value").apply()
        val backend = FakeKVStore()
        val prefs = MmkvSharedPreferencesAdapter("editor_test", legacy, backend)

        // AOSP 语义：clear().put(k, v) → 先清空、再写入 k
        prefs.edit().clear().putString("k", "v").apply()

        assertEquals("v", backend.map["k"])
        assertEquals("v", legacy.getString("k", null))
        assertFalse(backend.map.containsKey("old"))
        assertFalse(legacy.contains("old"))
    }

    @Test
    fun `clear resets migration flag so stale xml is not re-imported`() {
        AppFoundationConfig.kvBackend = AppFoundationConfig.KvBackend.MMKV_DUAL_WRITE
        val legacy = FakeSharedPreferences()
        legacy.edit().putString("legacyKey", "legacyValue").apply()
        val backend = FakeKVStore()
        MmkvSharedPreferencesAdapter("clear_flag_test", legacy, backend)

        // 首次构造时导入并打标记
        assertEquals(true, backend.map[MmkvSharedPreferencesAdapter.MIGRATION_FLAG])

        // 清空后立刻补回标记：clear() 不能把标记一起清掉（否则下次启动会重新导入陈旧 XML）
        MmkvSharedPreferencesAdapter("clear_flag_test", legacy, backend).edit().clear().apply()
        assertEquals(true, backend.map[MmkvSharedPreferencesAdapter.MIGRATION_FLAG])

        // 模拟「旧版本又往 XML 写了旧值」：标记在，就不应该被重新导入覆盖
        backend.putString("legacyKey", "newValue")
        legacy.edit().putString("legacyKey", "staleXmlValue").apply()
        val reloaded = MmkvSharedPreferencesAdapter("clear_flag_test", legacy, backend)
        assertEquals("newValue", reloaded.getString("legacyKey", ""))
    }
}
