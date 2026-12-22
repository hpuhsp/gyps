package com.swallow.fly.base.app

import android.content.Context
import androidx.annotation.NonNull
import com.google.gson.GsonBuilder
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * @Description:
 * @Author:   Hsp
 * @Email:    1101121039@qq.com
 * @CreateTime:     2020/8/30 10:20
 * @UpdateRemark:   3.0.0-alpha10：移除冗余 RepositoryManager 提供方法（统一走 @Inject constructor）
 */
@Module
@InstallIn( SingletonComponent::class)
object AppModule {
    interface GsonConfiguration {
        fun configGson(
            @NonNull context: Context?,
            @NonNull builder: GsonBuilder?
        )
    }
}