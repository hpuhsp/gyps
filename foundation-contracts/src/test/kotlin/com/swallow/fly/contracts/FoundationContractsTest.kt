package com.swallow.fly.contracts

import com.swallow.fly.base.viewmodel.PagingUiState
import com.swallow.fly.http.crypto.CRYPTO_PROTOCOL_V1
import com.swallow.fly.http.crypto.CRYPTO_PROTOCOL_V2
import com.swallow.fly.http.RetryPolicy
import com.swallow.fly.http.applyRetryPolicy
import com.swallow.fly.http.crypto.CryptoProvider
import com.swallow.fly.http.crypto.NoOpCryptoProvider
import com.swallow.fly.http.crypto.VersionNegotiatingCryptoProvider
import com.swallow.fly.http.error.ErrorDisplayStrategy
import com.swallow.fly.http.error.HttpError
import com.swallow.fly.http.error.NoOpErrorDisplayStrategy
import com.swallow.fly.http.result.BaseResponse
import com.swallow.fly.http.result.HttpResult
import com.swallow.fly.storage.KVStore
import com.swallow.fly.storage.AsyncKeyValueStore
import com.swallow.fly.storage.BlockingAsyncKeyValueStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `:foundation-contracts` 契约行为测试（3.0.0-alpha04，纯 JVM，无 Android/Robolectric）。
 */
class FoundationContractsTest {

    // ---------- CryptoProvider 多版本协商 ----------

    private class FakeProvider : VersionNegotiatingCryptoProvider {
        override val algorithm: String = "fake-v1"
        override fun encrypt(plain: ByteArray): ByteArray = plain.map { (it + 1).toByte() }.toByteArray()
        override fun decrypt(cipher: ByteArray): ByteArray = cipher.map { (it - 1).toByte() }.toByteArray()
    }

    @Test
    fun `NoOpCryptoProvider 默认兼容 V1 且透传`() {
        val plain = "hello".toByteArray()
        assertEquals("none", NoOpCryptoProvider.algorithm)
        assertEquals(CRYPTO_PROTOCOL_V1, NoOpCryptoProvider.protocolVersion)
        assertEquals(setOf(CRYPTO_PROTOCOL_V1), NoOpCryptoProvider.supportedVersions())
        assertSame(plain, NoOpCryptoProvider.encrypt(plain))
        assertArrayEquals(plain, NoOpCryptoProvider.decrypt(plain, CRYPTO_PROTOCOL_V1))
    }

    @Test
    fun `VersionNegotiatingCryptoProvider 默认 V1 兼容 未知版本显式失败`() {
        val provider = FakeProvider()
        assertEquals(CRYPTO_PROTOCOL_V1, provider.protocolVersion)
        assertArrayEquals(provider.encrypt("AB".toByteArray()), provider.encrypt("AB".toByteArray(), CRYPTO_PROTOCOL_V1))
        assertArrayEquals("AB".toByteArray(), provider.decrypt(provider.encrypt("AB".toByteArray(), CRYPTO_PROTOCOL_V1), CRYPTO_PROTOCOL_V1))
        assertThrows(UnsupportedOperationException::class.java) {
            provider.encrypt("AB".toByteArray(), CRYPTO_PROTOCOL_V2)
        }
        assertThrows(UnsupportedOperationException::class.java) {
            provider.decrypt("AB".toByteArray(), CRYPTO_PROTOCOL_V2)
        }
    }

    @Test
    fun `CryptoProvider 接口本体保持两方法不变（加法式扩展）`() {
        val methods = CryptoProvider::class.java.methods.map { it.name }.toSet()
        assertTrue(methods.containsAll(listOf("getAlgorithm", "encrypt", "decrypt")))
        assertEquals(0, CryptoProvider::class.java.declaredMethods.count { it.name == "encrypt" && it.parameterCount == 2 })
    }

    // ---------- RetryPolicy + 指数退避 ----------

    @Test
    fun `RetryPolicy exponential 产生有上限的指数退避序列`() {
        val policy = RetryPolicy.exponential(
            maxRetries = 3,
            initialDelayMillis = 100,
            maxDelayMillis = 500,
            backoffFactor = 2.0
        )
        assertEquals(100L, policy.delayMillisForAttempt(0))
        assertEquals(200L, policy.delayMillisForAttempt(1))
        assertEquals(400L, policy.delayMillisForAttempt(2))
        assertEquals(500L, policy.delayMillisForAttempt(3))
        assertEquals(0L, RetryPolicy.Idempotent().delayMillisForAttempt(0))
    }

    @Test
    fun `applyRetryPolicy None 不重试 Idempotent 按 maxRetries 重试`() = runTest {
        var noneAttempts = 0
        val noneFlow: Flow<Int> = flow {
            noneAttempts++
            error("boom")
        }
        val noneResult = runCatching { noneFlow.applyRetryPolicy(RetryPolicy.None).toList() }
        assertTrue(noneResult.isFailure)
        assertEquals(1, noneAttempts)

        var idemAttempts = 0
        val idemFlow: Flow<Int> = flow {
            idemAttempts++
            if (idemAttempts < 3) error("boom")
            emit(7)
        }
        val values = idemFlow.applyRetryPolicy(
            RetryPolicy.Idempotent(maxRetries = 2, initialDelayMillis = 10, backoffFactor = 2.0)
        ).toList()
        assertEquals(listOf(7), values)
        assertEquals(3, idemAttempts)
    }

    // ---------- PagingUiState ----------

    @Test
    fun `PagingUiState replace append fail 语义`() {
        val loading = PagingUiState<String>(isLoading = true)
        // loading 中不算空态；空列表且非 loading 才是空态
        assertTrue(!loading.isEmpty)
        assertTrue(PagingUiState<String>().isEmpty)
        assertTrue(!loading.canLoadMore)

        val first = loading.replace(listOf("a", "b"), page = 1, endReached = false)
        assertEquals(listOf("a", "b"), first.items)
        assertEquals(1, first.page)
        assertTrue(!first.isEmpty)
        assertTrue(first.canLoadMore)

        val second = first.append(listOf("c"), endReached = true)
        assertEquals(listOf("a", "b", "c"), second.items)
        assertEquals(2, second.page)
        assertTrue(!second.canLoadMore)

        val failed = second.copy(isLoadingMore = true).fail("网络错误")
        assertEquals("网络错误", failed.errorMessage)
        assertTrue(!failed.isLoadingMore)
        assertEquals(second.items, failed.items)
    }

    // ---------- 纯契约基础类型 ----------

    @Test
    fun `HttpResult HttpError 与 ErrorDisplayStrategy 保持原语义`() {
        val value = BaseResponse(code = 0, status = "success", message = "", data = listOf(1))
        assertTrue(value.isSuccessful())
        val success = HttpResult.Success(value)
        assertTrue(success is HttpResult.Success)
        val error = HttpError(HttpError.CODE_TIMEOUT, "timeout")
        var seen: HttpError? = null
        val strategy = ErrorDisplayStrategy { seen = it }
        strategy.display(error)
        assertSame(error, seen)
        NoOpErrorDisplayStrategy.display(error)
    }

    @Test
    fun `KVStore 与 AsyncKeyValueStore 接口保持稳定`() {
        val store = object : KVStore {
            private val map = mutableMapOf<String, Any>()
            override fun getString(key: String, defaultValue: String) = map[key] as? String ?: defaultValue
            override fun getInt(key: String, defaultValue: Int) = map[key] as? Int ?: defaultValue
            override fun getLong(key: String, defaultValue: Long) = map[key] as? Long ?: defaultValue
            override fun getFloat(key: String, defaultValue: Float) = map[key] as? Float ?: defaultValue
            override fun getBoolean(key: String, defaultValue: Boolean) = map[key] as? Boolean ?: defaultValue
            override fun getStringSet(key: String, defaultValue: Set<String>) = defaultValue
            override fun putString(key: String, value: String) { map[key] = value }
            override fun putInt(key: String, value: Int) { map[key] = value }
            override fun putLong(key: String, value: Long) { map[key] = value }
            override fun putFloat(key: String, value: Float) { map[key] = value }
            override fun putBoolean(key: String, value: Boolean) { map[key] = value }
            override fun putStringSet(key: String, value: Set<String>) {}
            override fun remove(key: String) { map.remove(key) }
            override fun clear() = map.clear()
            override fun contains(key: String) = map.containsKey(key)
            override fun allKeys() = map.keys
        }
        store.putString("k", "v")
        assertEquals("v", store.getString("k", ""))
        val async: AsyncKeyValueStore = BlockingAsyncKeyValueStore(store)
        assertTrue(async is BlockingAsyncKeyValueStore)
    }
}
