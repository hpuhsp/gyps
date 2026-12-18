package com.swallow.fly.http.di

import android.app.Application
import android.content.Context
import androidx.annotation.NonNull
import androidx.annotation.Nullable
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.swallow.fly.base.app.AppModule
import com.swallow.fly.base.app.config.FoundationConfig
import com.swallow.fly.http.CoroutineCallAdapterFactory
import com.swallow.fly.http.TimeoutCallAdapterFactory
import com.swallow.fly.http.interceptor.GlobalHttpHandler
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import me.jessyan.retrofiturlmanager.RetrofitUrlManager
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Singleton


/**
 * @Description: 网络库通用配置封装
 * @Author:   Hsp
 * @Email:    1101121039@qq.com
 * @CreateTime:     2020/9/16 16:03
 * @UpdateRemark:   更新说明：
 */
@Module
@InstallIn(SingletonComponent::class)
object ClientModule {
    const val DEFAULT_CONNECT_TIMEOUT_MS: Long = 10_000L
    const val DEFAULT_READ_TIMEOUT_MS: Long = 10_000L
    const val DEFAULT_WRITE_TIMEOUT_MS: Long = 10_000L
    const val DEFAULT_CALL_TIMEOUT_MS: Long = 30_000L

    @Suppress("DEPRECATION")
    @Singleton
    @Provides
    fun provideRetrofit(
        application: Application,
        @Nullable configuration: RetrofitConfiguration?,
        builder: Retrofit.Builder,
        client: OkHttpClient,
        httpUrl: HttpUrl,
        goon: Gson
    ): Retrofit {
        builder
            .baseUrl(httpUrl)
            .client(client)
        configuration?.configRetrofit(application, builder)
        builder
            // 3.0.0-alpha04：Retrofit 3 已原生支持 suspend；该自定义 Deferred 适配器仅为 alpha02 兼容保留并 @Deprecated
            .addCallAdapterFactory(CoroutineCallAdapterFactory())
            .addCallAdapterFactory(TimeoutCallAdapterFactory.create())
            .addConverterFactory(GsonConverterFactory.create(goon))
        return builder.build()
    }
    
    @Singleton
    @Provides
    fun provideClient(
        application: Application,
        @Nullable configuration: OkhttpConfiguration?,
        builder: OkHttpClient.Builder,
        @HandlerRequestInterceptor intercept: Interceptor,
        // 3.0.0-alpha03：GlobalConfigModule.Builder.addInterceptor 注册的业务拦截器（累加语义）
        interceptors: List<@JvmSuppressWildcards Interceptor>,
        @Nullable handler: GlobalHttpHandler?
    ): OkHttpClient {
        // 3.0.0-alpha04：connect/read/write/call 四类超时统一从 FoundationConfig 读取（缺省仍为 10/10/10/30s）
        val cfg = FoundationConfig.currentOrNull()
        builder
            .connectTimeout(cfg?.connectTimeoutMs ?: DEFAULT_CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .readTimeout(cfg?.readTimeoutMs ?: DEFAULT_READ_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .writeTimeout(cfg?.writeTimeoutMs ?: DEFAULT_WRITE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .callTimeout(cfg?.callTimeoutMs ?: DEFAULT_CALL_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        RetrofitUrlManager.getInstance().with(builder)
        if (handler != null)
            builder.addInterceptor(object : Interceptor {
                @Throws(IOException::class)
                override fun intercept(chain: Interceptor.Chain): Response {
                    return chain.proceed(handler.onHttpRequestBefore(chain, chain.request()))
                }
            })
        builder.addInterceptor(intercept)
        // 业务自定义拦截器（在框架拦截器之后、configuration 之前装配，保持原有扩展点顺序）
        for (item in interceptors) {
            builder.addInterceptor(item)
        }
        
        configuration?.configOkhttp(application, builder)
        return RetrofitUrlManager.getInstance().with(builder)
            .build()
    }
    
    @Singleton
    @Provides
    fun provideRetrofitBuilder(): Retrofit.Builder {
        return Retrofit.Builder()
    }
    
    @Singleton
    @Provides
    fun provideClientBuilder(): OkHttpClient.Builder {
        return OkHttpClient.Builder()
    }
    
    @Singleton
    @Provides
    fun provideGson(
        application: Application,
        @Nullable configuration: AppModule.GsonConfiguration?
    ): Gson {
        val builder = GsonBuilder()
        configuration?.configGson(application, builder)
        return builder.create()
    }
    
    /**
     * [Retrofit] 自定义配置接口
     */
    interface RetrofitConfiguration {
        fun configRetrofit(
            @NonNull context: Context?,
            @NonNull builder: Retrofit.Builder?
        )
    }
    
    /**
     * [OkHttpClient] 自定义配置接口
     */
    interface OkhttpConfiguration {
        fun configOkhttp(
            @NonNull context: Context,
            @NonNull builder: OkHttpClient.Builder
        )
    }
}