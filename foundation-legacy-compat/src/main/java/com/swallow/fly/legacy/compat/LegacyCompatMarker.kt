package com.swallow.fly.legacy.compat

/**
 * 空兼容桥标记类（3.0.0-alpha04；3.0.0-alpha12 同步版本号）。
 *
 * `:foundation-legacy-compat` 仅保留 5 项老库 + immersionbar + 14 个老基类：
 * - 5 项老库：eventbus / easypermissions / utilcodex / multidex / lifecycle-common-java8，以及 immersionbar；
 * - 14 个老基类：从 `:swallow` 迁入并按原包名/原路径保留的 BaseActivity/BaseFragment/BaseLazyFragment/FastBaseActivity/
 *   BaseViewModel/NonStickyLiveData/BaseStateEvent/IActivity/IFragment/ViewBehavior/CustomProgressDialog/SSLSocketClient/
 *   storage.FoundationConfig/GlobalConfiguration。
 *
 * 保证老项目显式同时依赖 `dream-whale` 与 `foundation-legacy-compat` 时零源码改动。
 */
object LegacyCompatMarker {
    const val VERSION: String = "3.0.0-alpha12"
}
