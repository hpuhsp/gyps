package com.swallow.fly.contract

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Wave 9（gyps 3.0.0-alpha11）收官净化契约测试：
 * 1) foundation-bom 生成的 POM 不含任何公司内网私有坐标 `com.walle.mobile`；
 * 2) foundation-bom 源码（含 Javadoc/POM description）无 `com.walle.mobile` 残留，且约束自身三坐标 alpha09；
 * 3) Wave 8 审核 Nit：PermissionRequester.enqueue 入口已补 `if (request.cancelled) return` 守卫；
 * 4) module-manifest 与 LegacyCompatMarker 文案更新为“仅保留 5 项老库 + immersionbar + 14 个老基类”。
 */
class Wave9PurifyContractTest {

    @Test
    fun `foundation-bom 生成的 POM 不含公司内网私有坐标`() {
        val pom = File("../foundation-bom/build/publications/bom/pom-default.xml")
        assertTrue("未生成 foundation-bom POM：${pom.absolutePath}", pom.isFile)
        val text = pom.readText()
        assertTrue("POM 必须是 foundation-bom", text.contains("<artifactId>foundation-bom</artifactId>"))
        assertFalse("foundation-bom POM 不得包含 com.walle.mobile", text.contains("com.walle.mobile"))
        assertFalse("foundation-bom POM 不得包含 com/walle/mobile", text.contains("com/walle/mobile"))
        val document = javax.xml.parsers.DocumentBuilderFactory.newInstance()
            .newDocumentBuilder()
            .parse(pom)
        val nodes = document.getElementsByTagName("dependency")
        val coordinates = HashSet<String>()
        for (i in 0 until nodes.length) {
            val element = nodes.item(i) as org.w3c.dom.Element
            fun child(tag: String): String =
                element.getElementsByTagName(tag).item(0)?.textContent?.trim().orEmpty()
            coordinates.add("${child("groupId")}:${child("artifactId")}:${child("version")}")
        }
        listOf(
            "io.github.hpuhsp:dream-whale:3.0.0-alpha11",
            "io.github.hpuhsp:foundation-contracts:3.0.0-alpha11",
            "io.github.hpuhsp:foundation-legacy-compat:3.0.0-alpha11",
            "androidx.startup:startup-runtime:1.2.0",
            "com.squareup.okhttp3:okhttp:5.4.0"
        ).forEach { coordinate ->
            assertTrue("foundation-bom POM 缺少公网坐标约束：$coordinate（实际：$coordinates）", coordinates.contains(coordinate))
        }
        assertTrue("foundation-bom 不得约束 com.walle.mobile:base", coordinates.none { it.startsWith("com.walle.mobile") })
    }

    @Test
    fun `foundation-bom 源码与文案无内网私有坐标残留`() {
        val bomSource = File("../foundation-bom/build.gradle").readText()
        assertFalse("foundation-bom/build.gradle 不得含 com.walle.mobile（含注释/描述）", bomSource.contains("com.walle.mobile"))
        assertFalse("foundation-bom/build.gradle 不得声明 com.walle.mobile 依赖", bomSource.contains("com.walle.mobile:base"))
        assertTrue(bomSource.contains("3.0.0-alpha11"))
        val manifest = File("../module-manifest.json").readText()
        assertFalse("module-manifest 不得残留 com.walle.mobile", manifest.contains("com.walle.mobile"))
    }

    @Test
    fun `Wave8 Nit PermissionRequester enqueue 入口已取消守卫`() {
        val source = File("src/main/java/com/swallow/fly/ext/permission/PermissionCompat.kt").readText()
        val enqueue = source.substringAfter("private fun enqueue(request: Request) {").substringBefore("private fun launchNextIfAny()")
        assertTrue("enqueue 入口必须包含 if (request.cancelled) return 守卫", enqueue.contains("if (request.cancelled) return"))
        // 入口检查 + 锁内检查（避免检查后被取消的竞态）
        assertTrue(
            "enqueue 应在入口与同步块内各做一次 cancelled 检查",
            Regex("""if\s*\(request\.cancelled\)\s*return""").findAll(enqueue).count() >= 2
        )
    }

    @Test
    fun `module-manifest 与 LegacyCompatMarker 描述文案更新且版本 alpha09`() {
        val manifest = File("../module-manifest.json").readText()
        assertTrue(manifest.contains("\"version\": \"3.0.0-alpha11\""))
        assertTrue(manifest.contains("仅保留 5 项老库 + immersionbar + 14 个老基类"))
        assertTrue(manifest.contains("\"branch\": \"develop\""))
        assertFalse(manifest.contains("feat/wave10-kotlin-hilt-3.0.0-alpha11"))
        val marker = File("../foundation-legacy-compat/src/main/java/com/swallow/fly/legacy/compat/LegacyCompatMarker.kt").readText()
        assertTrue(marker.contains("仅保留 5 项老库 + immersionbar + 14 个老基类"))
        assertTrue(marker.contains("const val VERSION: String = \"3.0.0-alpha11\""))
        assertFalse(marker.contains("room / glide / retrofit / mmkv"))
    }
}
