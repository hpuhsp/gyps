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
package com.swallow.fly.http;

import java.security.SecureRandom;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;

import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSession;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/**
 * @Description: 信任全部证书的 SSL 工具（历史遗留，**仅保留 ABI 兼容，禁止在生产使用**）。
 * @Author: Hsp
 * @Email: 1101121039@qq.com
 * @CreateTime: 2020/9/16 17:43
 * @UpdateRemark: 3.0.0-alpha06：标记 @Deprecated 并补充安全警告
 *
 * @deprecated **安全警告**：本类的 {@link #getTrustManager()} 接受任意服务端证书，
 * {@link #getHostnameVerifier()} 对任意主机名返回 true，会关闭 TLS 证书与主机名校验，
 * 使 HTTPS 连接可被中间人攻击（MITM）。请勿在生产环境使用；使用 OkHttp 默认的
 * {@code OkHttpClient.Builder().build()} / 系统默认 TrustManager 即可。本类仅因下游
 * 可能仍引用其静态方法而保留签名，计划在 4.0 移除。
 */
@Deprecated
public class SSLSocketClient {

    /**
     * 获取信任全部证书的 SSLSocketFactory。
     *
     * @deprecated 禁用 TLS 证书校验，存在 MITM 风险；请使用系统默认 SSLSocketFactory。
     */
    @Deprecated
    public static javax.net.ssl.SSLSocketFactory getSSLSocketFactory() {
        try {
            SSLContext sslContext = SSLContext.getInstance("SSL");
            sslContext.init(null, getTrustManagers(), new SecureRandom());
            return sslContext.getSocketFactory();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    //获取TrustManager
    private static TrustManager[] getTrustManagers() {
        TrustManager[] trustAllCerts = new TrustManager[]{getTrustManager()};
        return trustAllCerts;
    }

    /**
     * 获取信任全部证书的 HostnameVerifier。
     *
     * @deprecated 恒返回 true，关闭主机名校验，存在 MITM 风险；请移除自定义 HostnameVerifier。
     */
    @Deprecated
    public static HostnameVerifier getHostnameVerifier() {
        HostnameVerifier hostnameVerifier = new HostnameVerifier() {
            @Override
            public boolean verify(String s, SSLSession sslSession) {
                return true;
            }
        };
        return hostnameVerifier;
    }

    /**
     * 获取信任全部证书的 TrustManager。
     *
     * @deprecated 信任任意证书（含自签名/过期/劫持证书），仅兼容历史调用保留。
     */
    @Deprecated
    public static X509TrustManager getTrustManager() {
        return new MyTrustManager();
    }

    private static final class MyTrustManager implements X509TrustManager {

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType) throws CertificateException {

        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType) throws CertificateException {

        }

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            return new X509Certificate[0];
        }
    }
}
