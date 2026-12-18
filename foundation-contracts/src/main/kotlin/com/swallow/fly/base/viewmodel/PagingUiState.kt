package com.swallow.fly.base.viewmodel

/**
 * 通用分页 UI 状态模板（3.0.0-alpha04，UDF 友好、纯 Kotlin、零 Android 依赖）。
 *
 * 与 `BaseUiStateViewModel<PagingUiState<T>, E>` 组合使用：
 * - 状态不可变（`data class` + `copy`），符合单向数据流；
 * - [append] 用于加载更多、[replace] 用于下拉刷新/首屏；
 * - 保留最小字段集合，业务可在自己的 UiState 里包一层扩展。
 */
data class PagingUiState<T>(
    val items: List<T> = emptyList(),
    val page: Int = 0,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isRefreshing: Boolean = false,
    val endReached: Boolean = false,
    val errorMessage: String? = null
) {

    /** 首屏加载中或列表为空时为「空态候选」（仍由 UI 决定是否展示空视图）。 */
    val isEmpty: Boolean
        get() = items.isEmpty() && !isLoading

    /** 列表是否还有下一页。 */
    val canLoadMore: Boolean
        get() = !endReached && !isLoading && !isLoadingMore && items.isNotEmpty()

    /** 首屏/刷新替换当前列表。 */
    fun replace(
        newItems: List<T>,
        page: Int = 1,
        endReached: Boolean = false,
        errorMessage: String? = null
    ): PagingUiState<T> = copy(
        items = newItems,
        page = page,
        isLoading = false,
        isLoadingMore = false,
        isRefreshing = false,
        endReached = endReached,
        errorMessage = errorMessage
    )

    /** 加载更多追加下一页（自动去重由调用方保证，这里保持顺序追加语义）。 */
    fun append(
        moreItems: List<T>,
        page: Int = this.page + 1,
        endReached: Boolean = false,
        errorMessage: String? = null
    ): PagingUiState<T> = copy(
        items = items + moreItems,
        page = page,
        isLoading = false,
        isLoadingMore = false,
        isRefreshing = false,
        endReached = endReached,
        errorMessage = errorMessage
    )

    /** 加载更多/刷新失败（保留已有条目）。 */
    fun fail(message: String?): PagingUiState<T> = copy(
        isLoading = false,
        isLoadingMore = false,
        isRefreshing = false,
        errorMessage = message
    )
}
