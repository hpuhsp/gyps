package com.swallow.fly.storage

/**
 * 兼容壳（3.0.0-alpha04 起 **@Deprecated**）：KV 存储后端开关已合并到
 * [com.swallow.fly.base.app.config.FoundationConfig]（唯一真源）。
 *
 * 本对象保留只为下游既有源码/字节码零割裂（`import com.swallow.fly.storage.FoundationConfig`
 * 与 `FoundationConfig.kvBackend` / `FoundationConfig.KvBackend` 均继续可用），所有读写都委托到
 * 新配置对象，不再保存独立状态。
 */
@Deprecated(
    "3.0.0-alpha04：已合并到 com.swallow.fly.base.app.config.FoundationConfig（同名字段 kvBackend/migrateFromSp），请改用新包名"
)
object FoundationConfig {

    /** 兼容枚举（映射到 [com.swallow.fly.base.app.config.FoundationConfig.KvBackend]）。 */
    @Deprecated("Use com.swallow.fly.base.app.config.FoundationConfig.KvBackend")
    enum class KvBackend {
        /** MMKV 为主，旧 SharedPreferences 镜像双写（默认，灰度期推荐） */
        MMKV_DUAL_WRITE,

        /** 只走旧 SharedPreferences，完全关闭 MMKV（回滚开关） */
        LEGACY_SP_ONLY
    }

    var kvBackend: KvBackend
        get() = when (com.swallow.fly.base.app.config.FoundationConfig.kvBackend) {
            com.swallow.fly.base.app.config.FoundationConfig.KvBackend.LEGACY_SP_ONLY -> KvBackend.LEGACY_SP_ONLY
            com.swallow.fly.base.app.config.FoundationConfig.KvBackend.MMKV_DUAL_WRITE -> KvBackend.MMKV_DUAL_WRITE
        }
        set(value) {
            com.swallow.fly.base.app.config.FoundationConfig.kvBackend = when (value) {
                KvBackend.LEGACY_SP_ONLY ->
                    com.swallow.fly.base.app.config.FoundationConfig.KvBackend.LEGACY_SP_ONLY
                KvBackend.MMKV_DUAL_WRITE ->
                    com.swallow.fly.base.app.config.FoundationConfig.KvBackend.MMKV_DUAL_WRITE
            }
        }

    var migrateFromSp: Boolean
        get() = com.swallow.fly.base.app.config.FoundationConfig.migrateFromSp
        set(value) {
            com.swallow.fly.base.app.config.FoundationConfig.migrateFromSp = value
        }

    /** MMKV 多进程模式开关（3.0.0-alpha06 新增，默认 false = SINGLE_PROCESS_MODE 保兼容）。 */
    var multiProcess: Boolean
        get() = com.swallow.fly.base.app.config.FoundationConfig.kvMultiProcess
        set(value) {
            com.swallow.fly.base.app.config.FoundationConfig.kvMultiProcess = value
        }

    /** DSL 式配置（兼容旧写法）；宿主可在 Application 初始化时覆盖。 */
    fun configure(block: Builder.() -> Unit) {
        Builder().apply(block).applyTo()
    }

    class Builder {
        private var backend: KvBackend = kvBackend
        private var migrate: Boolean = migrateFromSp
        private var multiProcess: Boolean = this@FoundationConfig.multiProcess

        fun kvBackend(value: KvBackend) = apply { backend = value }

        fun migrateFromSp(value: Boolean) = apply { migrate = value }

        fun multiProcess(value: Boolean) = apply { multiProcess = value }

        internal fun applyTo() {
            kvBackend = backend
            migrateFromSp = migrate
            this@FoundationConfig.multiProcess = multiProcess
        }
    }
}

