package com.swallow.fly.contract

import com.swallow.fly.base.app.config.FoundationConfig as AppFoundationConfig
import com.swallow.fly.storage.MmkvSharedPreferencesAdapter
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * KV 适配器契约测试（纯 JVM，FakeSharedPreferences + FakeKVStore）：
 * 1) 首次构造时把旧 SP 全量导入后端并写幂等标记；
 * 2) 写操作 MMKV 主写 + 旧 SP 镜像双写；
 * 3) getAll() 不抛异常且包含两端数据；
 * 4) kvBackend=LEGACY_SP_ONLY 时不发生迁移（回滚开关）；
 * 5) 不同 spName 的后端互不串数据（由注入的后端实例隔离）。
 */
class MmkvDualWriteAdapterTest {

    private val legacy = FakeSharedPreferences()
    private val backend = FakeKVStore()

    @After
    fun tearDown() {
        AppFoundationConfig.kvBackend = AppFoundationConfig.KvBackend.MMKV_DUAL_WRITE
        AppFoundationConfig.migrateFromSp = true
    }

    @Test
    fun `first open imports legacy values once`() {
        legacy.map["access_token"] = "token-123"
        legacy.map["is_login"] = true
        legacy.map["count"] = 7

        val adapter = MmkvSharedPreferencesAdapter("SH_omp", legacy, backend)

        assertEquals("token-123", backend.getString("access_token", ""))
        assertEquals(true, backend.getBoolean("is_login", false))
        assertEquals(7, backend.getInt("count", 0))
        assertTrue(backend.getBoolean(MmkvSharedPreferencesAdapter.MIGRATION_FLAG, false))
        assertEquals("token-123", adapter.getString("access_token", ""))
    }

    @Test
    fun `migration is idempotent and does not overwrite newer backend values`() {
        legacy.map["k"] = "old"
        MmkvSharedPreferencesAdapter("SH_omp", legacy, backend)

        // 后端已被业务改成新值
        backend.putString("k", "new")
        // 再次构造（模拟下次启动）不应把旧值写回
        val adapter = MmkvSharedPreferencesAdapter("SH_omp", legacy, backend)

        assertEquals("new", adapter.getString("k", ""))
    }

    @Test
    fun `write goes to backend and mirrors to legacy sp`() {
        val adapter = MmkvSharedPreferencesAdapter("SH_omp", legacy, backend)

        adapter.edit().putString("username", "hsp").putLong("ts", 123L).apply()

        assertEquals("hsp", backend.getString("username", ""))
        assertEquals(123L, backend.getLong("ts", 0L))
        assertEquals("hsp", legacy.map["username"])   // 镜像双写
        assertEquals(123L, legacy.map["ts"])
    }

    @Test
    fun `remove and clear are mirrored`() {
        legacy.map["a"] = "1"
        val adapter = MmkvSharedPreferencesAdapter("SH_omp", legacy, backend)
        adapter.edit().remove("a").apply()
        assertFalse(adapter.contains("a"))
        assertFalse(legacy.map.containsKey("a"))

        adapter.edit().putString("b", "2").apply()
        adapter.edit().clear().apply()
        assertTrue(backend.allKeys().none { it != MmkvSharedPreferencesAdapter.MIGRATION_FLAG })
    }

    @Test
    fun `getAll does not throw and contains values from both sides`() {
        legacy.map["legacy_only"] = "L"
        val adapter = MmkvSharedPreferencesAdapter("SH_omp", legacy, backend)
        adapter.edit().putString("new_key", "N").apply()

        val all = adapter.getAll()
        assertEquals("N", all["new_key"])
        assertEquals("L", all["legacy_only"])
        assertFalse(all.containsKey(MmkvSharedPreferencesAdapter.MIGRATION_FLAG))
    }

    @Test
    fun `legacy backend switch skips migration`() {
        AppFoundationConfig.migrateFromSp = false
        legacy.map["only_legacy"] = "x"

        val adapter = MmkvSharedPreferencesAdapter("SH_omp", legacy, backend)

        assertEquals(0, backend.map.size)
        assertEquals("x", adapter.getString("only_legacy", ""))
    }
}
