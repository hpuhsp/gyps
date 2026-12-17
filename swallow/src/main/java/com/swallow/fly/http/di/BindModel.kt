package com.swallow.fly.http.di

import com.swallow.fly.http.interceptor.RequestInterceptor
import com.swallow.fly.http.manager.IRepositoryManager
import com.swallow.fly.http.manager.RepositoryManager
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.Interceptor

/**
 * @Description:
 * @Author:   Hsp
 * @Email:    1101121039@qq.com
 * @CreateTime:     2020/9/16 18:14
 * @UpdateRemark:   更新说明：
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class BindModel {
    @HandlerRequestInterceptor
    @Binds
    abstract fun bindInterceptor(interceptor: RequestInterceptor): Interceptor

    /** 3.0.0-alpha03：接口绑定（@Binds），为 IRepositoryManager 留出可替换/可测试 seam。 */
    @Binds
    abstract fun bindRepositoryManager(manager: RepositoryManager): IRepositoryManager
}