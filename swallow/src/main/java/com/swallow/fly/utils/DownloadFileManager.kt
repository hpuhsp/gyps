package com.swallow.fly.utils

import com.swallow.fly.ext.logd
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * @Description: 文件下载
 * @Author:   Hsp
 * @Email:    1101121039@qq.com
 * @CreateTime:     2020/10/21 11:02
 * @UpdateRemark:   3.0.0-alpha06：共享 OkHttpClient、校验 HTTP 状态/空响应体、流自动关闭、异常回调 onFail
 */
object DownloadFileManager {

    private const val DEFAULT_BUFFER_SIZE = 8192

    @Volatile
    private var sharedClient: OkHttpClient? = null

    /** 共享单例默认客户端：避免每次下载 new OkHttpClient() 泄漏连接池/线程池。 */
    private fun defaultClient(): OkHttpClient {
        sharedClient?.let { return it }
        return synchronized(this) {
            sharedClient ?: OkHttpClient().also { sharedClient = it }
        }
    }

    /**
     * 指定 Url 下载文件（使用共享默认客户端）。
     */
    @JvmStatic
    fun download(url: String, saveFile: File, callBack: StateCallBack) {
        download(defaultClient(), url, saveFile, callBack)
    }

    /**
     * 指定 Url 下载文件（支持注入自定义 [OkHttpClient]，由调用方管理连接池/生命周期）。
     */
    @JvmStatic
    fun download(client: OkHttpClient, url: String, saveFile: File, callBack: StateCallBack) {
        val request: Request = Request.Builder().url(url).build()
        // 异步线程
        client.newCall(request)
            .enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    logd { "------------下载失败！--------> $e" }
                    callBack.downloadFailure()
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        response.use { resp ->
                            if (!resp.isSuccessful) {
                                logd { "------------下载失败！HTTP ${resp.code} ${resp.message}" }
                                callBack.downloadFailure()
                                return
                            }
                            val body = resp.body
                            if (body == null) {
                                logd { "------------下载失败！响应体为空" }
                                callBack.downloadFailure()
                                return
                            }
                            body.byteStream().use { inputStream ->
                                FileOutputStream(saveFile).use { fileOutputStream ->
                                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                                    var len: Int
                                    while (inputStream.read(buffer).also { len = it } != -1) {
                                        fileOutputStream.write(buffer, 0, len)
                                    }
                                    fileOutputStream.flush()
                                }
                            }
                        }
                        callBack.downloadSuccess(saveFile)
                    } catch (e: IOException) {
                        cleanupPartialFile(saveFile)
                        logd { "------------下载失败！--------> $e" }
                        callBack.downloadFailure()
                    } catch (e: Exception) {
                        cleanupPartialFile(saveFile)
                        logd { "------------下载失败！--------> $e" }
                        callBack.downloadFailure()
                    }
                }
            })
    }

    /**
     * 清理写流中断产生的半截文件（3.0.0-alpha07 Nit-2）：仅删除已存在的 saveFile，失败不覆盖原始异常。
     */
    private fun cleanupPartialFile(saveFile: File) {
        runCatching { if (saveFile.exists()) saveFile.delete() }
    }

    /**
     * 下载结果回调
     */
    interface StateCallBack {
        fun downloadFailure()
        fun downloadSuccess(file: File)
    }
}
