package com.swallow.fly.contract

import android.app.Application
import android.content.SharedPreferences
import android.net.Uri
import androidx.fragment.app.Fragment
import com.swallow.fly.db.AppDataBase
import com.swallow.fly.db.AppDataBaseManager
import com.swallow.fly.http.cache.LocalShareResource
import com.hsp.resource.router.ARouterManager
import com.hsp.resource.router.TheRouterCompat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ABI 契约测试（离线 JVM，反射）：
 * 锁定下游（comp-android / smartfactory / LivestockFarmingHub）依赖的公共类与签名，
 * 任何破坏性改动（改构造器、删方法、改返回类型）都会在这里失败。
 */
class AbiCompatibilityContractTest {

    @Test
    fun `LocalShareResource keeps SharedPreferences constructor and MAX_VALUE default`() {
        val ctor = LocalShareResource::class.java.getDeclaredConstructor(SharedPreferences::class.java)
        assertNotNull("LocalShareResource 构造器必须是 (@Inject constructor(prefs: SharedPreferences))", ctor)

        val prefs = FakeSharedPreferences()
        val resource = ctor.newInstance(prefs)

        val getLong = LocalShareResource::class.java.getMethod("getLong", String::class.java)
        assertEquals(java.lang.Long.TYPE, getLong.returnType)
        assertEquals(Long.MAX_VALUE, getLong.invoke(resource, "not_exist"))

        val saveLong = LocalShareResource::class.java.getMethod("saveLong", String::class.java, java.lang.Long.TYPE)
        saveLong.invoke(resource, "k", 42L)
        assertEquals(42L, getLong.invoke(resource, "k"))
    }

    @Test
    fun `AppDataBaseManager keeps constructor and sync CRUD signatures`() {
        val ctor = AppDataBaseManager::class.java.getDeclaredConstructor(AppDataBase::class.java)
        assertNotNull("AppDataBaseManager 构造器必须是 (AppDataBase)", ctor)

        val methods = AppDataBaseManager::class.java.methods.map { it.name to it.parameterTypes.size }
        assertTrue("save(cacheId,key,jsonData) 缺失", methods.contains("save" to 3))
        assertTrue("get(key) 缺失", methods.contains("get" to 1))
        assertTrue("delete(key) 缺失", methods.contains("delete" to 1))

        // Phase 3 新增的协程方法必须存在（suspend 在 JVM 上是 Continuation 多一个参数）
        assertTrue("saveSuspend 缺失", methods.any { it.first == "saveSuspend" })
        assertTrue("getSuspend 缺失", methods.any { it.first == "getSuspend" })
        assertTrue("deleteSuspend 缺失", methods.any { it.first == "deleteSuspend" })
    }

    @Test
    fun `ARouterManager keeps init inject build facade`() {
        assertNotNull(ARouterManager::class.java.getMethod("init", Application::class.java))
        assertNotNull(ARouterManager::class.java.getMethod("inject", Any::class.java))
        assertNotNull(ARouterManager::class.java.getMethod("build", String::class.java))
    }

    @Test
    fun `TheRouterCompat keeps Uri and Fragment helpers`() {
        assertNotNull(TheRouterCompat::class.java.getMethod("build", Uri::class.java))
        assertNotNull(TheRouterCompat::class.java.getMethod("build", String::class.java))
        val createFragment = TheRouterCompat::class.java.getMethod("createFragment", String::class.java)
        assertEquals(Fragment::class.java, createFragment.returnType)
    }
}
