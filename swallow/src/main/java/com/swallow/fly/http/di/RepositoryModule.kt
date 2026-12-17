package com.swallow.fly.http.di

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import com.swallow.fly.http.cache.LocalShareResource
import com.swallow.fly.storage.KVStoreFactory
import com.swallow.fly.storage.StorageNamespace
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object RepositoryModule {
    
    @Provides
    @Singleton
    fun provideUserInfoRepository(sharedPreferences: SharedPreferences): LocalShareResource {
        // 3.0.0-alpha03：直接用 @Inject 构造器，不再经手动单例 getInstance（避免 Hilt 之外的第二真相源）
        return LocalShareResource(sharedPreferences)
    }
    
    @Provides
    @Singleton
    fun provideSharedPreferences(application: Application): SharedPreferences {
        // Phase 3：统一走 KV 工厂（MMKV 主写 + 旧 SP 镜像双写，可回滚）
        return KVStoreFactory.sharedPreferences(application, StorageNamespace.SH_OMP)
    }
}
