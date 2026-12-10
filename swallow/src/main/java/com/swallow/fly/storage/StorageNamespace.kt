package com.swallow.fly.storage

/**
 * @Description: 存储命名空间登记表（唯一真源）。
 *               所有 KV 容器名都必须在这里登记，禁止业务侧写散落的字符串字面量。
 *
 *               注意：[DEVICE_IDENTITY] 对应的是 flysdk `AppUtils` 直接读写的 `dev_id.xml`，
 *               该文件格式为 XML（非 SharedPreferences），Phase 3 保持其独立实现，只做登记。
 */
object StorageNamespace {

    /** 账号/身份（LocalShareResource，gyps） */
    const val SH_OMP = "SH_omp"

    /** 通用 KV（PrefsExt 默认命名空间，gyps） */
    const val DEFAULT_SP = "default_sp"

    /** 设备与企业域（AppLocalResource，flysdk） */
    const val EQUIPMENT_SP = "equipment_sp"

    /** 综合业务配置（comp-android 的 ComprehensiveLocalResource） */
    const val COMPREHENSIVE_SP = "comprehensive_sp"

    /** 配置类命名空间（保留） */
    const val CONFIG = "config"

    /** 设备唯一标识 XML 文件（不进 KV 后端，仅登记用途） */
    const val DEVICE_IDENTITY = "dev_id.xml"

    /** 全部需要 KV 后端托管的命名空间 */
    val KV_NAMESPACES: List<String> = listOf(
        SH_OMP, DEFAULT_SP, EQUIPMENT_SP, COMPREHENSIVE_SP, CONFIG
    )
}
