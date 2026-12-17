package com.swallow.fly.http.crypto

/**
 * Strategy：业务报文加解密契约（P0 铺垫，3.0.0-alpha03）。
 *
 * 背景：comp-android 的 `ComprehensiveHttpHandlerImpl` 目前把 AES 密钥与 `AES/ECB/PKCS5Padding`
 * 直接写在业务源码里（Eva P0-1 / Moon F-C4 邻域）。本接口把「加解密算法与密钥来源」抽象成可替换策略：
 * - 库**不内置任何密钥**；
 * - 宿主通过 `FoundationConfig.Builder.cryptoProvider(...)` 注入自己的实现（后续可平滑从 ECB 升级到 AES/GCM）；
 * - 未注入时使用 [NoOpCryptoProvider]（明文透传，行为等同未启用）。
 *
 * 实现要求：
 * - 必须线程安全（OkHttp 拦截器会在多线程调用）；
 * - 不得在日志/异常信息里输出密钥或明文；
 * - 加解密失败应抛出异常，由上层转成结构化错误，不得吞掉。
 */
interface CryptoProvider {

    /** 算法标识（用于日志/诊断，例如 "AES/ECB/PKCS5Padding"、"AES/GCM/NoPadding"），不得包含密钥。 */
    val algorithm: String

    fun encrypt(plain: ByteArray): ByteArray

    fun decrypt(cipher: ByteArray): ByteArray
}

/** 默认策略：明文透传（不加密、不解密）。 */
object NoOpCryptoProvider : CryptoProvider {

    override val algorithm: String = "none"

    override fun encrypt(plain: ByteArray): ByteArray = plain

    override fun decrypt(cipher: ByteArray): ByteArray = cipher
}
