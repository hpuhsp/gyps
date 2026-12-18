package com.swallow.fly.http.error

/**
 * Strategy：错误「怎么展示」（纯契约，3.0.0-alpha04 迁入 `:foundation-contracts`）。
 *
 * 网络层（`com.swallow.fly.http.ResponseErrorListenerImpl`）只调用本接口，
 * 不知道具体是 Toast、Snackbar、日志还是无操作——库默认使用 [NoOpErrorDisplayStrategy]（无任何 UI 副作用）；
 * 宿主需要 Toast 时在 `FoundationConfig.Builder.errorDisplayStrategy(...)` 显式装配
 * `ToastErrorDisplayStrategy`（实现依赖 Android `Context`，保留在 `swallow` 模块、包名不变），
 * 或在 Activity/Fragment 层用 `BaseUiStateViewModel.events` 自行展示。
 *
 * 模块边界：本文件必须保持零 `android.*` / `androidx.*` 依赖（KMM & 插件化前置）。
 */
fun interface ErrorDisplayStrategy {
    fun display(error: HttpError)
}

/** 默认策略：不做任何展示（纯库行为，无 Context、无 UI 线程要求）。 */
object NoOpErrorDisplayStrategy : ErrorDisplayStrategy {
    override fun display(error: HttpError) = Unit
}
