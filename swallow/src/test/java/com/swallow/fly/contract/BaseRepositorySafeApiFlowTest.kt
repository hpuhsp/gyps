package com.swallow.fly.contract

import com.swallow.fly.base.repository.BaseRepository
import com.swallow.fly.base.repository.ErrorHandler
import com.swallow.fly.http.result.HttpResult
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Moon M-1：`BaseRepository.safeApiFlow` 的纯 JVM 行为测试。
 *
 * testability seam = [ErrorHandler] 接口：[BaseRepository.errorHandler] 默认取 Hilt 注入的
 * `RepositoryManager`，测试里覆写返回假实现，因此**不需要 Android Application、不需要 mockito**。
 */
class BaseRepositorySafeApiFlowTest {

    private class FakeErrorHandler(private val mapped: Throwable?) : ErrorHandler {
        var lastCause: Throwable? = null
        override fun handleResponseError(cause: Throwable?): Throwable? {
            lastCause = cause
            return mapped
        }
    }

    /** 走构造器 seam（AC-7 的构造器重载） */
    private class TestRepository(private val handler: ErrorHandler?) : BaseRepository(handler ?: NoopHandler) {
        fun <T> run(call: suspend () -> T) = safeApiFlow(call)
    }

    /** 无处理器的仓库：用于验证 handleError 的回落行为 */
    private class BareRepository : BaseRepository() {
        fun handle(cause: Throwable?) = handleError(cause)
    }

    private object NoopHandler : ErrorHandler {
        override fun handleResponseError(cause: Throwable?): Throwable? = null
    }

    @Test
    fun `success emits HttpResult Success with the payload`() = runBlocking {
        val repo = TestRepository(FakeErrorHandler(null))

        val results = repo.run { "payload" }.toList()

        assertEquals(1, results.size)
        assertTrue(results[0] is HttpResult.Success)
        assertEquals("payload", (results[0] as HttpResult.Success).value)
    }

    @Test
    fun `failure emits HttpResult Failure with the mapped throwable`() = runBlocking {
        val original = IllegalStateException("boom")
        val mapped = RuntimeException("mapped")
        val handler = FakeErrorHandler(mapped)
        val repo = TestRepository(handler)

        val results = repo.run<Unit> { throw original }.toList()

        assertEquals(1, results.size)
        assertTrue("必须是 Failure，不能是 Error 之类的新变体", results[0] is HttpResult.Failure)
        assertEquals(mapped, (results[0] as HttpResult.Failure).throwable)
        assertEquals("原始异常要交给 handler", original, handler.lastCause)
    }

    @Test
    fun `failure keeps the original throwable when handler maps to null`() = runBlocking {
        val original = IllegalArgumentException("keep me")
        val repo = TestRepository(FakeErrorHandler(null))

        val results = repo.run<Unit> { throw original }.toList()

        assertEquals(original, (results[0] as HttpResult.Failure).throwable)
    }

    @Test
    fun `handleError falls back to the cause when no handler is injected`() {
        val repo = BareRepository()
        val cause = RuntimeException("no handler")

        assertEquals(cause, repo.handle(cause))
    }

    @Test
    fun `constructor seam is used before the hilt injected field`() = runBlocking {
        val mapped = RuntimeException("from constructor")
        val repo = TestRepository(FakeErrorHandler(mapped))

        val results = repo.run<Unit> { throw IllegalStateException("x") }.toList()

        assertEquals(mapped, (results[0] as HttpResult.Failure).throwable)
    }

    @Test
    fun `cancellation is rethrown instead of being swallowed`() = runBlocking {
        val repo = TestRepository(FakeErrorHandler(RuntimeException("should not be used")))
        var cancelled = false
        try {
            repo.run<Unit> { throw kotlinx.coroutines.CancellationException("取消") }.toList()
        } catch (_: kotlinx.coroutines.CancellationException) {
            cancelled = true
        }
        assertTrue("CancellationException 必须原样抛出，不能变成 Failure", cancelled)
    }
}
