package com.swallow.fly.http

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.retryWhen

/**
 * 显式重试策略（Strategy，3.0.0-alpha04 起 `:foundation-contracts` 公共契约）。
 *
 * 与 comp-android `com.hnsh.compapp.common.ext.RetryPolicy` 语义一致：
 * - [None]：默认策略，非幂等请求（POST/PUT/DELETE/上传）**严禁**重试；
 * - [Idempotent]：仅用于显式标记为幂等的 GET/只读接口；支持可选指数退避参数，
 *   默认 `initialDelayMillis = 0` 保持 alpha03 行为（立即重试一次）。
 *
 * 注意：这是 additve 公共契约，comp 现有同名类型仍在 comp 内，后续波次再切到本契约，避免重复类冲突。
 */
sealed interface RetryPolicy {

    /** 不重试。 */
    data object None : RetryPolicy

    /**
     * 幂等请求重试。
     *
     * @param maxRetries 最大重试次数（不含首次请求）
     * @param initialDelayMillis 首次重试前的延迟（毫秒，默认 0 保持 alpha03 行为）
     * @param maxDelayMillis 退避上限（毫秒）
     * @param backoffFactor 指数退避因子（> 1）
     */
    data class Idempotent(
        val maxRetries: Long = 1L,
        val initialDelayMillis: Long = 0L,
        val maxDelayMillis: Long = 2_000L,
        val backoffFactor: Double = 2.0
    ) : RetryPolicy {

        /** 第 [attempt] 次重试（从 0 开始）前的退避延迟，受 [maxDelayMillis] 封顶。 */
        fun delayMillisForAttempt(attempt: Int): Long {
            if (initialDelayMillis <= 0L) return 0L
            if (attempt <= 0) return initialDelayMillis.coerceAtMost(maxDelayMillis)
            val factor = if (backoffFactor <= 1.0) 1.0 else backoffFactor
            val raw = initialDelayMillis.toDouble() * Math.pow(factor, attempt.toDouble())
            return raw.toLong().coerceAtLeast(0L).coerceAtMost(maxDelayMillis)
        }
    }

    companion object {
        /**
         * 指数退避幂等重试的便捷构造（默认最多 2 次重试、200ms 起、2 倍退避、上限 2s）。
         */
        @JvmStatic
        fun exponential(
            maxRetries: Long = 2L,
            initialDelayMillis: Long = 200L,
            maxDelayMillis: Long = 2_000L,
            backoffFactor: Double = 2.0
        ): Idempotent = Idempotent(
            maxRetries = maxRetries,
            initialDelayMillis = initialDelayMillis,
            maxDelayMillis = maxDelayMillis,
            backoffFactor = backoffFactor
        )
    }
}

/**
 * 按 [RetryPolicy] 对 Flow 应用重试；默认无退避、不改变 alpha03 语义。
 *
 * - 协程取消（[CancellationException]）永远不重试；
 * - 仅在 `attempt < maxRetries` 时继续重试（attempt 从 0 开始）。
 */
fun <T> Flow<T>.applyRetryPolicy(policy: RetryPolicy): Flow<T> = when (policy) {
    RetryPolicy.None -> this
    is RetryPolicy.Idempotent -> {
        if (policy.maxRetries <= 0L) {
            this
        } else {
            retryWhen { cause, attempt ->
                if (cause is CancellationException || attempt >= policy.maxRetries) {
                    false
                } else {
                    val delayMs = policy.delayMillisForAttempt(attempt.toInt())
                    if (delayMs > 0L) delay(delayMs)
                    true
                }
            }
        }
    }
}
