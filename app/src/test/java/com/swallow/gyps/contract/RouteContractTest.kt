package com.swallow.gyps.contract

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 路由契约单测（纯 JVM，无 Robolectric）：
 * 直接校验 TheRouter 1.4.0-rc1 在 :app 生成的 routeMap.json，
 * 保证「顶层是数组 / path 以 / 开头 / 全局唯一」三条硬约束不被破坏。
 */
class RouteContractTest {

    private val routeMapFile = File("src/main/assets/therouter/routeMap.json")

    private fun paths(): List<String> {
        val array = JSONArray(routeMapFile.readText())
        return (0 until array.length()).map { i ->
            array.getJSONObject(i).optString("path")
        }
    }

    @Test
    fun `routeMap exists and is a json array`() {
        assertTrue("routeMap.json 不存在：${routeMapFile.absolutePath}", routeMapFile.isFile)
        val text = routeMapFile.readText().trim()
        assertTrue("routeMap 顶层应为 JSON 数组（TheRouter 1.4.0-rc1 实测行为）", text.startsWith("["))
        assertTrue("routeMap 顶层应为 JSON 数组", text.endsWith("]"))
    }

    @Test
    fun `every route has a non blank path starting with slash`() {
        val paths = paths()
        // gyps 自身没有 @Route 页面，TheRouter 插件仍会生成空数组 []（证明插件生效）。
        // 这里只校验「有路由时形状正确」，跨模块真实路由由 2B/2C 的下游工程覆盖。
        paths.forEach { path ->
            assertTrue("path 为空", path.isNotBlank())
            assertTrue("path 必须以 / 开头：$path", path.startsWith("/"))
        }
    }

    @Test
    fun `route paths are globally unique`() {
        val paths = paths()
        val duplicates = paths.groupBy { it }.filterValues { it.size > 1 }.keys
        assertTrue("存在重复 path：$duplicates", duplicates.isEmpty())
        assertEquals("path 去重前后数量应一致", paths.size, paths.toSet().size)
    }
}
