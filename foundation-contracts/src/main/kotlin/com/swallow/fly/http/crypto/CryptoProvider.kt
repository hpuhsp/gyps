package com.swallow.fly.http.crypto

/**
 * Strategy：业务报文加解密契约（P0 铺垫，3.0.0-alpha03；3.0.0-alpha04 迁入 `:foundation-contracts`）。
 *
 * 背景：comp-android 的 `ComprehensiveHttpHandlerImpl` 曾把 AES 密钥与 `AES/ECB/PKCS5Padding`
 * 直接写在业务源码里（Eva P0-1 / Moon F-C4 邻域）。本接口把「加解密算法与密钥来源」抽象成可替换策略：
 * - 库**不内置任何密钥**；
 * - 宿主通过 `FoundationConfig.Builder.cryptoProvider(...)` 注入自己的实现（后续可平滑从 ECB 升级到 AES/GCM）；
 * - 未注入时使用 [NoOpCryptoProvider]（明文透传，行为等同未启用）。
 *
 * 实现要求：
 * - 必须线程安全（OkHttp 拦截器会在多线程调用）；
 * - 不得在日志/异常信息里输出密钥或明文；
 * - 加解密失败应抛出异常，由上层转成结构化错误，不得吞掉。
 *
 * 模块边界：本文件必须保持零 `android.*` / `androidx.*` 依赖（KMM & 插件化前置）。
 */
interface CryptoProvider {

    /** 算法标识（用于日志/诊断，例如 "AES/ECB/PKCS5Padding"、"AES/GCM/NoPadding"），不得包含密钥。 */
    val algorithm: String

    fun encrypt(plain: ByteArray): ByteArray

    fun decrypt(cipher: ByteArray): ByteArray
}

/** 协议版本标识：V1 = 现有 ECB/Base64 协议（默认兼容）。 */
const val CRYPTO_PROTOCOL_V1: String = "v1"

/** 协议版本标识：V2 = 后续灰度切换的 AES/GCM 协议预留。 */
const val CRYPTO_PROTOCOL_V2: String = "v2"

/**
 * 多版本协商扩展接口（3.0.0-alpha04，Additive，不改变 [CryptoProvider] 既有 ABI）。
 *
 * 为后续「服务端灰度切 AES/GCM、客户端双轨兼容」铺路：
 * - 默认 [protocolVersion] = [CRYPTO_PROTOCOL_V1]（现有 ECB 实现无需改动即可被视为 V1 实现）；
 * - [encrypt]/[decrypt] 的单参数版本保持基类语义；
 * - 带 `version` 参数的重载仅在 version 命中 [protocolVersion] 时生效，未实现的版本显式抛
 *   [UnsupportedOperationException]，由上层转结构化错误，绝不静默降级成明文。
 */
interface VersionNegotiatingCryptoProvider : CryptoProvider {

    /** 当前生效协议版本（默认 V1，兼容存量实现）。 */
    val protocolVersion: String
        get() = CRYPTO_PROTOCOL_V1

    /** 该实现支持的协议版本集合（默认只含 [protocolVersion]）。 */
    fun supportedVersions(): Set<String> = setOf(protocolVersion)

    /** 按协议版本加密；多版本实现需覆写并对每个 supportedVersion 给出正确处理。 */
    fun encrypt(plain: ByteArray, version: String): ByteArray {
        if (version != protocolVersion) {
            throw UnsupportedOperationException(
                "CryptoProvider($algorithm) 未实现协议版本 $version（当前默认 $protocolVersion）"
            )
        }
        return encrypt(plain)
    }

    /** 按协议版本解密；规则同 [encrypt]。 */
    fun decrypt(cipher: ByteArray, version: String): ByteArray {
        if (version != protocolVersion) {
            throw UnsupportedOperationException(
                "CryptoProvider($algorithm) 未实现协议版本 $version（当前默认 $protocolVersion）"
            )
        }
        return decrypt(cipher)
    }
}

/** 默认策略：明文透传（不加密、不解密）。 */
object NoOpCryptoProvider : VersionNegotiatingCryptoProvider {

    override val algorithm: String = "none"

    override val protocolVersion: String = CRYPTO_PROTOCOL_V1

    override fun encrypt(plain: ByteArray): ByteArray = plain

    override fun decrypt(cipher: ByteArray): ByteArray = cipher
}
