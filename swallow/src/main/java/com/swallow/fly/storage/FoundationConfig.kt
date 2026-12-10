package com.swallow.fly.storage

/**
 * @Description: KV 存储后端开关（Builder / DSL 风格）。
 *               默认 [KvBackend.MMKV_DUAL_WRITE]：MMKV 主写 + 旧 XML SharedPreferences 镜像双写；
 *               线上异常时可切 [KvBackend.LEGACY_SP_ONLY] 一行回滚到纯 SP（数据因双写仍然完整）。
 */
object FoundationConfig {

    enum class KvBackend {
        /** MMKV 为主，旧 SharedPreferences 镜像双写（默认，灰度期推荐） */
        MMKV_DUAL_WRITE,

        /** 只走旧 SharedPreferences，完全关闭 MMKV（回滚开关） */
        LEGACY_SP_ONLY
    }

    @Volatile
    var kvBackend: KvBackend = KvBackend.MMKV_DUAL_WRITE

    /** 是否允许首次把旧 SP 数据导入 MMKV（默认开启） */
    @Volatile
    var migrateFromSp: Boolean = true

    /** DSL 式配置；宿主可在 Application 初始化时覆盖 */
    fun configure(block: Builder.() -> Unit) {
        Builder().apply(block).applyTo()
    }

    class Builder {
        private var backend: KvBackend = kvBackend
        private var migrate: Boolean = migrateFromSp

        fun kvBackend(value: KvBackend) = apply { backend = value }

        fun migrateFromSp(value: Boolean) = apply { migrate = value }

        internal fun applyTo() {
            kvBackend = backend
            migrateFromSp = migrate
        }
    }
}
