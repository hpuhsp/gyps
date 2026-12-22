/*
 * Copyright 2018 JessYan
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.swallow.fly.http

import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * @Description: 信任全部证书的 SSL 工具（历史遗留，**仅保留 ABI 兼容，禁止在生产使用**）。
 * @Author: Hsp
 * @Email: 1101121039@qq.com
 * @CreateTime: 2020/9/16 17:43
 * @UpdateRemark: 3.0.0-alpha06：标记 @Deprecated 并补充安全警告；3.0.0-alpha10：Java → Kotlin（object + @JvmStatic）
 *
 * @deprecated **安全警告**：本类的 [getTrustManager] 接受任意服务端证书，
 * [getHostnameVerifier] 对任意主机名返回 true，会关闭 TLS 证书与主机名校验，
 * 使 HTTPS 连接可被中间人攻击（MITM）。请勿在生产环境使用；使用 OkHttp 默认的
 * `OkHttpClient.Builder().build()` / 系统默认 TrustManager 即可。本类仅因下游
 * 可能仍引用其静态方法而保留签名，计划在 4.0 移除。
 */
@Deprecated("3.0.0-alpha06：信任全部证书（MITM 风险），仅保留 ABI 兼容，禁止生产使用；4.0 移除")
object SSLSocketClient {

    /**
     * 获取信任全部证书的 SSLSocketFactory。
     *
     * @deprecated 禁用 TLS 证书校验，存在 MITM 风险；请使用系统默认 SSLSocketFactory。
     */
    @JvmStatic
    @Deprecated("禁用 TLS 证书校验，存在 MITM 风险；请使用系统默认 SSLSocketFactory。")
    fun getSSLSocketFactory(): javax.net.ssl.SSLSocketFactory {
        try {
            val sslContext = SSLContext.getInstance("SSL")
            sslContext.init(null, getTrustManagers(), SecureRandom())
            return sslContext.socketFactory
        } catch (e: Exception) {
            throw RuntimeException(e)
        }
    }

    //获取TrustManager
    private fun getTrustManagers(): Array<TrustManager> {
        return arrayOf(getTrustManager())
    }

    /**
     * 获取信任全部证书的 HostnameVerifier。
     *
     * @deprecated 恒返回 true，关闭主机名校验，存在 MITM 风险；请移除自定义 HostnameVerifier。
     */
    @JvmStatic
    @Deprecated("恒返回 true，关闭主机名校验，存在 MITM 风险；请移除自定义 HostnameVerifier。")
    fun getHostnameVerifier(): HostnameVerifier {
        return HostnameVerifier { _, _ -> true }
    }

    /**
     * 获取信任全部证书的 TrustManager。
     *
     * @deprecated 信任任意证书（含自签名/过期/劫持证书），仅兼容历史调用保留。
     */
    @JvmStatic
    @Deprecated("信任任意证书（含自签名/过期/劫持证书），仅兼容历史调用保留。")
    fun getTrustManager(): X509TrustManager {
        return MyTrustManager()
    }

    private class MyTrustManager : X509TrustManager {

        @Throws(CertificateException::class)
        override fun checkClientTrusted(chain: Array<X509Certificate>?, authType: String?) {
        }

        @Throws(CertificateException::class)
        override fun checkServerTrusted(chain: Array<X509Certificate>?, authType: String?) {
        }

        override fun getAcceptedIssuers(): Array<X509Certificate> {
            return emptyArray()
        }
    }
}
