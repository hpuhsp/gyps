package com.swallow.fly.contract

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Room schema 契约测试（离线 JVM）：
 * `AppDataBase` 保持 version=1 且开启了 exportSchema，构建会产出
 * `swallow/schemas/com.swallow.fly.db.AppDataBase/1.json`；
 * 该文件必须入库并锁住表结构（后续加表必须走 Migration，不能悄悄 destructive）。
 */
class RoomSchemaContractTest {

    private val schemaFile = File("schemas/com.swallow.fly.db.AppDataBase/1.json")

    @Test
    fun `schema file exists`() {
        assertTrue("缺少 Room schema：${schemaFile.absolutePath}", schemaFile.isFile)
    }

    @Test
    fun `schema pins version 1 and app_cache table`() {
        val json = JSONObject(schemaFile.readText())
        val db = json.getJSONObject("database")
        assertEquals("version 必须保持 1（Phase 3 不升版）", 1, db.getInt("version"))

        val tables = db.getJSONArray("entities")
        val names = (0 until tables.length()).map { tables.getJSONObject(it).getString("tableName") }
        assertTrue("app_cache 表缺失：$names", names.contains("app_cache"))
    }
}
