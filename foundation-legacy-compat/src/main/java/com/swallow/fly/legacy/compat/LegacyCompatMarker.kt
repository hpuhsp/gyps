package com.swallow.fly.legacy.compat

/**
 * 空兼容桥标记类（3.0.0-alpha04；3.0.0-alpha08 同步版本号）。
 *
 * `:foundation-legacy-compat` 不提供业务代码，只通过 `api` 依赖承接从 `:swallow` 收窄出来的
 * 老旧过渡依赖（eventbus / easypermissions / utilcodex / room / glide / retrofit / mmkv 等），
 * 保证下游升级 `dream-whale` 时 classpath 与 import 零改动。
 */
object LegacyCompatMarker {
    const val VERSION: String = "3.0.0-alpha08"
}
