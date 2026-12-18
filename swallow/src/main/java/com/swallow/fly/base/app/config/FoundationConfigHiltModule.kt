package com.swallow.fly.base.app.config

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/**
 * 3.0.0-alpha04：提供默认的空 [FoundationConfigContributor] 多绑定，
 * 保证宿主未添加任何 contributor 时 `Set<FoundationConfigContributor>` 在 Hilt 图中仍可解析。
 */
@Module
@InstallIn(SingletonComponent::class)
object FoundationConfigHiltModule {

    @Provides
    @IntoSet
    fun provideNoOpContributor(): FoundationConfigContributor = NoOpFoundationConfigContributor
}
