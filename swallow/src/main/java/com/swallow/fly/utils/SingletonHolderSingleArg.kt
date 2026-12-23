package com.swallow.fly.utils

/**
 * Used to allow Singleton with arguments in Kotlin while keeping the code efficient and safe.
 *
 */
open class SingletonHolderSingleArg<out T, in A>(private val creator: (A) -> T) {

    @Volatile
    private var instance: T? = null

    @Deprecated("请通过 Hilt @Inject 获取单例，避免绕过 Hilt 图产生第二实例；4.0 移除")
    fun getInstance(arg: A): T =
        instance ?: synchronized(this) {
            instance ?: creator(arg).apply {
                instance = this
            }
        }
}