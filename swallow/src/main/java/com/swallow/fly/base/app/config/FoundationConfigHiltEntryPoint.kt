package com.swallow.fly.base.app.config

import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * Hilt 声明式配置入口（3.0.0-alpha04）。
 *
 * 宿主把自己的配置写成 `FoundationConfigContributor` 并通过 `@IntoSet` 多绑定进来：
 * 无需反射扫描 manifest，也不依赖 `ConfigModule` 单例注册顺序。
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface FoundationConfigHiltEntryPoint {
    fun foundationConfigContributors(): Set<@JvmSuppressWildcards FoundationConfigContributor>
}
