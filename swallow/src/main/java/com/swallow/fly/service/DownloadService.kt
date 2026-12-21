package com.swallow.fly.service

import okhttp3.ResponseBody
import retrofit2.Call
import retrofit2.http.GET
import retrofit2.http.Streaming
import retrofit2.http.Url

/**
 * @Description:
 * @Author:   Hsp
 * @Email:    1101121039@qq.com
 * @CreateTime:     2020/10/21 11:04
 * @UpdateRemark:   更新说明：
 */
interface DownloadService {

    /**
     * 下载文件（3.0.0-alpha06 修复：Retrofit 不支持 `suspend` 返回 [Call]，改为直接返回 [ResponseBody]）。
     */
    @Streaming
    @GET
    suspend fun downloadFile(@Url url: String): ResponseBody

    /**
     * 旧的非 suspend Call 写法兼容入口（3.0.0-alpha06 保留，新代码请使用 [downloadFile]）。
     */
    @Deprecated("3.0.0-alpha06：请使用 suspend downloadFile(url): ResponseBody；保留 Call 兼容重载")
    @Streaming
    @GET
    fun downloadFileCall(@Url url: String): Call<ResponseBody>
}