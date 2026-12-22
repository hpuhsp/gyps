package com.swallow.fly.db

/**
 * @Description:
 * @Author:   Hsp
 * @Email:    1101121039@qq.com
 * @CreateTime:     2020/8/27 17:25
 * @UpdateRemark:   更新说明：
 */
//@Module
//@InstallIn(ApplicationComponent::class)
//object AppRoomModule {
//    /**
//     * @Provides 常用于被 @Module 注解标记类的内部的方法，并提供依赖项对象。
//     * @Singleton 提供单例
//     */
//    @Provides
//    @Singleton
//    fun provideAppDataBase(application: Application): AppDataBase {
//        return Room
//            .databaseBuilder(application, AppDataBase::class.java, "digital_app.db")
//            .fallbackToDestructiveMigration()
//            .allowMainThreadQueries()
//            .build()
//    }
//}

import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * @Description:
 * @Author:   Hsp
 * @Email:    1101121039@qq.com
 * @CreateTime:     2020/8/27 17:25
 * @UpdateRemark:   3.0.0-alpha10：移除冗余 AppDataBaseManager 提供方法（统一走 @Inject constructor）
 */
@Module
@InstallIn(SingletonComponent::class)
object AppRoomModule
