# 3.x → 4.x AI Agent 标准化开发参考手册

> 面向 AI Coding Agent 与 Android 工程师。本文只推荐已在三仓基线中验证过的写法；遇到未覆盖 API，先查 `MODULE.md`、`module-manifest.json`、`API_COMPATIBILITY.md` 与契约测试，不凭经验猜接口。当前开发验证基线为 Wave 12 `3.0.0-alpha12`（本地验证、待发布：底座 P0/P1 修复 + 文档/契约同步）；已发布基线为 Wave 11 `3.0.0-alpha11`（工具链与核心依赖最新稳定版对齐：Kotlin 2.4.21 / KSP 2.3.16 / AndroidX / OkHttp 5.4.0 / Glide 5.0.7 / MMKV 2.5.0；延续 Wave 10 Hilt 细节收敛 + 目标 4 模块 100% 纯 Kotlin 化终态）。

## 1. 当前三仓基线

| 仓库 | 当前基线 | 关键交付 | 单测 |
|---|---|---|---:|
| `gyps` | `3.0.0-alpha11`，`develop@546e4b6a461b5f400f98ff14095c89c694665b4e`，Tag `3.0.0-alpha11`（`b81ec0e8`） | 四坐标 Central `PUBLISHED`（deployment `d302b4e1-042f-4f2a-bb2d-0c8e2a7ebd8c`，repo1 13/13 HTTP 200）；Wave 11 对齐工具链与核心依赖（Kotlin 2.4.21 + 根 KGP 2.4.21、KSP 2.3.16、lifecycle 2.11.1、startup 1.2.0、navigation 2.10.2、MMKV 2.5.0、activity 1.8.2、core-ktx 1.18.0、okhttp 5.4.0、glide 5.0.7）；延续 Hilt 细节收敛与目标 4 模块 100% 纯 Kotlin 化（0 `.java`）；`Wave10PureKotlinAndHiltContractTest` 5 项 | `10 + 98 + 32 = 140` |
| `flysdk` | `develop@b587a096bd2e9d966cc85435f24fa05a396f0425`，MR `!13`，package `54`，Tag `canary/3.0.0-alpha11` | `com.walle.mobile:base:3.0.0-alpha11`（POM 0 命中 `foundation-legacy-compat` 与 `fastjson`）；移除源码 0 引用的 `fastjson:1.2.48`；0 业务源码改动；`:app:compileDebugKotlin` 通过 | `43` |
| `comp-android` | `develop@18f4cf849a8f0a27bd6afa7e9809369eca44ec17`，MR `!30`，Pipeline `18415` | 升 `3.0.0-alpha11` 并对齐 Kotlin 2.4.21 / KSP 2.3.16 / Glide 5.0.7 + 根 buildscript KGP 2.4.21；双壳显式保留 `foundation-legacy-compat`；routeMap `44/36`、M-1 门禁；`--refresh-dependencies` 全绿 | `105 + 39 = 144` |
| **合计** | — | 三仓 `3.0.0-alpha11`、`kapt=0`、CI/契约门禁全绿 | **327** |

> **Wave 12 本地开发基线**：`gyps` 版本号已同步至 `3.0.0-alpha12`（`module-manifest.json` 的 `branch` 保持 `develop`），底座 P0/P1 修复与 `Wave12CoreFixesContractTest`（12 项）已落盘；本地全量验证 gyps **10 + 110 + 32 = 152** 单测全绿、R8/Central 干跑/下游 comp 双壳（105 + 39）通过；本轮仅本地验证，未 commit、未 push、未上传 Maven Central。上表 `3.0.0-alpha11` 的已发布事实保留作历史基线。

门禁测试的标准名称为：`HiltArchitectureContractTest`、`Wave6QualityContractTest`、`Wave7CapabilityContractTest`、`Wave8CleanSplitContractTest`、`Wave9PurifyContractTest`、`Wave9BasePurifyContractTest`、`Wave10PureKotlinAndHiltContractTest`、`Wave12CoreFixesContractTest`、`ArchGuardrailContractTest`。其中 `ArchGuardrailContractTest` 在 `:app` 与 `:app-material` 各有一份；下游 Pipeline `18415` 的 `android_lint` 与 `code-rules` 必须成功。

`smartfactory` 与 `LivestockFarmingHub` 是下一批多仓推广对象。新项目只复制本手册的声明式启动、UDF、构造注入和契约测试模板，并只引 `foundation-bom` + `dream-whale`（或经由 `com.walle.mobile:base:3.0.0-alpha11`）；不得引入 `foundation-legacy-compat`、旧 `ConfigModule`、反射 Manifest 配置或双壳存量债务。首轮验收按仓自建基线：`ConfigModule` 保持 `0/0`，routeMap、重复文件与存量守卫数字首次接入时由各仓自行冻结，不套用 `comp-android` 专属的 `44/36`、`509`、`EventBus 46/49` 等数字；同时保留 M-1 和 `kapt=0` 守卫。

### 1.1 Wave 8 ~ Wave 11 双独立坐标、纯 Kotlin 化、Hilt 收敛与工具链对齐规则

| 坐标 | 新项目策略 | 老项目策略 |
|---|---|---|
| `io.github.hpuhsp:dream-whale:3.0.0-alpha11` | **干净核心坐标**：彻底剥离 `foundation-legacy-compat`、5 项老库（`eventbus`/`easypermissions`/`utilcodex`/`multidex`/`lifecycle-common-java8`）、`immersionbar`、`org.apache.http.legacy`、`legacy.support.v4`、5 项敏感 Manifest 权限（仅留 `INTERNET` + `ACCESS_NETWORK_STATE`）、14 个老基类/危险壳类与对应 ProGuard 规则；`BaseApplication` 改继承 `android.app.Application`，新增 `EdgeToEdgeExt` 并补齐 `PermissionRequester.enqueue` `cancelled` 守卫；Wave 10 完成 Hilt 细节收敛与目标 4 模块 100% 纯 Kotlin 化（0 `.java`；`DaggerAppComponent*` clean 后或排除 `build/` 为 0） | 与 legacy 坐标显式并列使用 |
| `com.walle.mobile:base:3.0.0-alpha11` | **干净企业门面坐标**：Wave 9 已消除 `:base` 内 5 处 `utilcodex` 并彻底移除 `api(libs.foundation.legacy.compat)`（POM 0 命中）；Wave 11 升级 `3.0.0-alpha11`（package `54`，MR `!13`，`develop@b587a096`，移除 `fastjson:1.2.48`，POM `foundation-legacy-compat`/`fastjson` 均 0 命中）；**即使经由 `flysdk:base` 创建的新企业项目也是 100% 彻底干净** | 与 `foundation-legacy-compat` 显式并列使用 |
| `io.github.hpuhsp:foundation-bom:3.0.0-alpha11` | **纯公网 BOM**：只管理公网坐标（gyps 自身三坐标 + 公网三方基础设施），POM 0 命中 `com.walle.mobile` | 同左 |
| `io.github.hpuhsp:foundation-legacy-compat:3.0.0-alpha11` | **严禁引入** | **仅由老业务项目（`comp-android`、`smartfactory`、`LivestockFarmingHub`）在各自 `app/build.gradle` 显式引入**，承接 14 个保包名老基类/壳类（含已纯 Kotlin 化的 `SSLSocketClient`）、5 项老库 + `immersionbar`、5 项敏感 Manifest 权限与对应 ProGuard 规则 |

`foundation-legacy-compat` 以 `compileOnly project(':swallow')` 编译，发布 POM 不绑定 `dream-whale`；老项目必须显式声明。`dream-whale` Manifest 仅保留 `INTERNET`、`ACCESS_NETWORK_STATE` 与 `FoundationAppStartupInitializer`，旧权限与旧 ProGuard 规则均由 legacy 坐标承接。现在不仅直连 `dream-whale` 的新项目干净，经由 `flysdk:base`（`com.walle.mobile:base:3.0.0-alpha11`）创建的新企业项目也 100% 彻底干净（`fastjson:1.2.48` 已彻底移除）；新项目**严禁**引入 `foundation-legacy-compat`，沉浸式统一使用 `com.swallow.fly.ext.enableEdgeToEdgeCompat()`（`EdgeToEdgeExt`，替代 `ImmersionBar`）。

> **口径说明**：①「目标 4 模块 100% 纯 Kotlin 化（0 `.java`）」仅指 `foundation-contracts`、`swallow`、`foundation-legacy-compat`、`app`；未发布 `base` 模块仍保留 5 个历史 Java widget（`BadgeView.java`、`MySegmentTabLayout.java`、`drop/{DropCover,DropFake,DropManager}.java`）。②`DaggerAppComponent* = 0` 以 `clean` 后或排除 `build/` 的全工作区扫描为准。③下文涉及 `44/36`、`509`、`EventBus 46/49` 等数字均为 `comp-android` 专属基线；`smartfactory` / `LivestockFarmingHub` 推广时按仓自建基线。

### 1.2 Wave 11 工具链与核心依赖矩阵

| 组件 | 版本 | 说明 |
|---|---|---|
| Kotlin (KGP) | **2.4.21** | AGP 9.5.3 内置 Kotlin 默认 KGP 2.2.10 无法读取 Kotlin 2.4 元数据；gyps / flysdk / comp-android 根 `buildscript` 均显式 `classpath org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21` |
| KSP | **2.3.16** | Maven Central 最新稳定（无 2.4.x）；Hilt / Room / Glide / TheRouter 注解处理全过 |
| AGP / Gradle / JDK | **9.5.3 / 9.6.0 / 21** | JVM target 17，compileSdk/targetSdk 36，minSdk 24 |
| lifecycle | **2.11.1** | 与 compileSdk 36 兼容 |
| startup-runtime | **1.2.0** | BOM 约束，`FoundationAppStartupInitializer` 使用 |
| navigation | **2.10.2** | 与 compileSdk 36 兼容 |
| MMKV | **2.5.0** | API / ProGuard（保留规则为 2.2.4 超集）/ SO（arm64-v8a、x86_64）专项核验兼容，`MmkvSharedPreferencesAdapter` 无需改动 |
| activity-ktx | **1.8.2（降级）** | 1.9.0 起 Kotlin 重写使 `ComponentActivity.onNewIntent(Intent)` 参数非空，破坏 `comp-android` 现有 `override fun onNewIntent(Intent?)`；1.8.2 是零割裂下最高可用稳定版 |
| core-ktx | **1.18.0（降级）** | 1.19.x/1.20.0 AAR `minCompileSdk=37`；1.18.0 是 compileSdk 36 下最高稳定版 |
| okhttp / logging-interceptor | **5.4.0（降级）** | `okhttp-android` 5.5.0/5.5.1 `minCompileSdk=37`；5.4.0 是 compileSdk 36 下最高稳定版；`foundation-bom` 20 条约束已同步 |
| glide / glide-ksp / okhttp3-integration | **5.0.7（降级）** | 5.0.9/5.0.10 AAR `minCompileSdk=37`；5.0.7 是 compileSdk 36 下最高稳定版 |

> Wave 11 三仓验证基线：gyps 140/140（10+98+32）、flysdk base 43/43、comp-android 105/39，合计仍为 **327/327**；Wave 11 未新增契约测试，仅同步工具链/依赖与版本断言。

## 2. AI Agent 写代码的总规则

1. **先读契约再写实现**：先定位目标模块的 `MODULE.md`、包名、现有构造器和测试，再产生代码。
2. **新代码走现代轨道**：配置贡献者、UDF、构造注入、KSP、显式 Room Migration、`suspend` API。
3. **旧 API 只兼容不扩散**：3.x 可以保留旧字段/构造器，但新调用点不得继续使用。
4. **每个修改都可被机器验证**：补充或更新契约测试、routeMap、ABI、Storage、Migration 和 M-1 检查。
5. **不猜路由 API**：TheRouter 1.4.0-rc1 的 Fragment 与 Uri 规则见第 7 节；禁止 `navigator.intent`。
6. **绝不写入秘密**：密钥只通过 `BuildConfig`/受保护 provider 注入；模板只能出现配置键名。

## 3. 黄金模板一：声明式启动配置

真实契约包名：`com.swallow.fly.base.app.config`。

`FoundationConfigContributor` 是 `fun interface`，签名必须保持：

```kotlin
fun interface FoundationConfigContributor {
    fun configure(context: Context, builder: FoundationConfig.Builder)
    val priority: Int
        get() = 0
}
```

### 3.1 业务配置实现

```kotlin
package com.example.app.config

import android.content.Context
import com.example.app.BuildConfig
import com.swallow.fly.base.app.config.FoundationConfig
import com.swallow.fly.base.app.config.FoundationConfigContributor
import com.swallow.fly.http.BaseUrl
import com.swallow.fly.http.ResponseErrorListenerImpl
import com.swallow.fly.http.crypto.NoOpCryptoProvider
import com.swallow.fly.http.error.DefaultErrorMapper
import com.swallow.fly.http.error.ToastErrorDisplayStrategy
import com.swallow.fly.http.interceptor.RequestInterceptor
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import javax.inject.Inject

class GlobalConfiguration @Inject constructor() : FoundationConfigContributor {
    override fun configure(context: Context, builder: FoundationConfig.Builder) {
        builder
            .baseurl(object : BaseUrl {
                override fun url(): HttpUrl? =
                    "https://example.invalid/".toHttpUrlOrNull()
            })
            .isDebug(BuildConfig.DEBUG)
            .errorMapper(DefaultErrorMapper())
            .errorDisplayStrategy(ToastErrorDisplayStrategy(context))
            // 3.0.0-alpha12：显式写出全局错误监听；未显式配置时默认也会委托
            // ResponseErrorListenerImpl(errorMapper, errorDisplayStrategy)，不再静默吞错。
            .responseErrorListener(ResponseErrorListenerImpl(context))
            // 3.0.0-alpha12：未显式指定时 printHttpLogLevel 默认随 isDebug 联动；
            // 本行是显式覆盖示例（debug=ALL / release=NONE）。
            .printHttpLogLevel(
                if (BuildConfig.DEBUG) RequestInterceptor.Level.ALL
                else RequestInterceptor.Level.NONE
            )
            .cryptoProvider(NoOpCryptoProvider)
    }
}
```

模板使用 `https://example.invalid/` 与 `NoOpCryptoProvider`，可在无敏感配置条件下编译；生产项目必须替换为受保护的业务 BaseUrl/CryptoProvider，不能把真实地址或密钥写入源码。

Wave 12 模板要点（`3.0.0-alpha12`）：

- **`.responseErrorListener(ResponseErrorListenerImpl(context))`**：`GlobalConfigModule.provideResponseErrorListener()` 自 `3.0.0-alpha12` 起在未显式配置时默认委托 `ResponseErrorListenerImpl(config.errorMapper, config.errorDisplayStrategy)`，不再回退到无日志、无展示的 no-op `IDENTITY_ERROR_LISTENER`。模板显式写出以明确错误提示意图并兼容旧版本；宿主显式传入的 listener 始终优先。需要 Toast 时配置 `ToastErrorDisplayStrategy(context)`，release 或纯日志场景可用 `NoOpErrorDisplayStrategy`。
- **`.printHttpLogLevel(...)`**：未显式调用时默认随 `.isDebug(...)` 联动——`isDebug=false` → `RequestInterceptor.Level.NONE`（release 不打印、不窥视 HTTP 响应体），`isDebug=true` → `RequestInterceptor.Level.ALL`；显式调用 `.printHttpLogLevel(NONE|REQUEST|RESPONSE|ALL)` 始终覆盖联动值（与调用顺序无关）。
- **`imageLoaderInterceptor(...)` 归属边界**：该配置只注入供 Glide 使用的 `@ImageLoaderInterceptor` 拦截器；`dream-whale` 不自带、不注册全局 `@AppGlideModule`（也不生成 `GeneratedAppGlideModuleImpl`），由 `flysdk:base` 的 `FlyGlideModule` 或宿主自己的唯一 `@GlideModule` 消费，避免与下游 `@AppGlideModule` 冲突；当前也不提供 `LibraryGlideModule`，以免重复替换 OkHttp loader/Registry，计划在 4.0 统一 Glide 装配方案。

### 3.2 Hilt 多绑定与安装

```kotlin
package com.example.app.config

import com.swallow.fly.base.app.config.FoundationConfigContributor
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
abstract class AppConfigurationModule {
    @Binds
    @IntoSet
    abstract fun bindGlobalConfiguration(
        implementation: GlobalConfiguration
    ): FoundationConfigContributor
}
```

Application 侧使用真实 API：

```kotlin
@HiltAndroidApp
class ExampleApplication : Application() {
    override fun onCreate() {
        check(FoundationConfigBootstrap.installFromHilt(this)) {
            "FoundationConfig 安装失败：检查 contributor 多绑定与 baseurl"
        }
        super.onCreate()
    }
}
```

新代码禁止 `ConfigModule`、Manifest `meta-data` 配置和 `ManifestParser` 反射扫描。3.x 兼容壳可继续存在，但 4.0 会移除。

## 4. 黄金模板二：Modern 页面 + UDF

真实包名：

- `com.swallow.fly.base.view.ModernActivity`
- `com.swallow.fly.base.view.ModernFragment`
- `com.swallow.fly.base.viewmodel.BaseUiStateViewModel`

`BaseUiStateViewModel<S, E>` 的语义是：`StateFlow<S>` 可重放状态，`Channel<E>` 一次性事件。不要把 Toast、导航等事件塞进 StateFlow。

```kotlin
@Immutable
data class OrderUiState(
    val loading: Boolean = false,
    val orderId: String? = null,
    val error: String? = null
)

sealed interface OrderUiEvent {
    data class ShowMessage(val text: String) : OrderUiEvent
    data object Close : OrderUiEvent
}

@HiltViewModel
class OrderViewModel @Inject constructor(
    private val repository: OrderRepository
) : BaseUiStateViewModel<OrderUiState, OrderUiEvent>() {

    override fun initialState(): OrderUiState = OrderUiState()

    fun load(id: String) {
        // 真实实现中调用 repository.safeApiFlow；只通过 setState/sendEvent 改变 UI
    }
}
```

### 4.1 Activity 模板

```kotlin
@AndroidEntryPoint
class OrderActivity : ModernActivity<ActivityOrderBinding>() {
    override val bindingInflater = ActivityOrderBinding::inflate
    private val viewModel: OrderViewModel by viewModels()

    override fun onViewReady(savedInstanceState: Bundle?) {
        bind(viewModel, ::render, ::handleEvent)
    }

    private fun render(state: OrderUiState) {
        binding.progress.isVisible = state.loading
    }

    private suspend fun handleEvent(event: OrderUiEvent) {
        when (event) {
            is OrderUiEvent.ShowMessage -> binding.root.context.toastOnMain(event.text)
            OrderUiEvent.Close -> finish()
        }
    }
}
```

### 4.2 Fragment 模板

```kotlin
@AndroidEntryPoint
class OrderFragment : ModernFragment<FragmentOrderBinding>() {
    override val bindingInflater = FragmentOrderBinding::inflate
    private val viewModel: OrderViewModel by viewModels()

    override fun onViewReady(view: View, savedInstanceState: Bundle?) {
        bind(viewModel, ::render, ::handleEvent)
    }

    private fun render(state: OrderUiState) {
        binding.title.text = state.orderId.orEmpty()
    }

    private suspend fun handleEvent(event: OrderUiEvent) {
        if (event is OrderUiEvent.ShowMessage) {
            binding.root.context.toastOnMain(event.text)
        }
    }
}
```

`ModernFragment` 内部在 `onDestroyView()` 置空 binding，并以 `viewLifecycleOwner.repeatOnLifecycle(STARTED)` 收集；Agent 不得把收集改回 Fragment 自身生命周期。

## 5. 黄金模板三：网络与 Repository

### 5.1 构造注入 + safeApiFlow

真实接口包名：`com.swallow.fly.http.manager.IRepositoryManager`。

```kotlin
class OrderRepository @Inject constructor(
    rm: IRepositoryManager
) : BaseRepository(rm) {

    fun order(id: String): Flow<HttpResult<OrderDto>> =
        safeApiFlow(RetryPolicy.None) {
            obtainService(OrderService::class.java).order(id)
        }
}
```

`BaseRepository` 保留 `RepositoryManager` 旧重载与字段注入 ABI，但新代码必须使用 `IRepositoryManager` 构造器。`safeApiFlow` 自动切 `Dispatchers.IO`、捕获异常、调用 `handleError` 并发射 `HttpResult.Failure`；不得写不存在的 `HttpResult.Error`。

### 5.2 ErrorMapper / RetryPolicy

```kotlin
val flow = safeApiFlow(RetryPolicy.Idempotent(maxRetries = 2)) {
    obtainService(OrderService::class.java).refresh(id)
}
```

- 非幂等写操作使用 `RetryPolicy.None`。
- 仅可证明幂等的读操作才使用 `RetryPolicy.Idempotent`。
- 网络层负责 `ErrorMapper`，UI Toast 由 `ErrorDisplayStrategy` 决定；不要在 Repository 直接调用 Toast。

### 5.3 DownloadService

```kotlin
interface DownloadService {
    @Streaming
    @GET
    suspend fun downloadFile(@Url url: String): ResponseBody
}
```

旧 `downloadFileCall(@Url url): Call<ResponseBody>` 仅作为 `@Deprecated` 兼容入口；禁止新增 `suspend fun ...: Call<ResponseBody>`。

## 6. 黄金模板四：权限与跨页事件

### 6.1 PermissionCompat

真实包名：`com.swallow.fly.ext.permission`。

```kotlin
class OrderFragment : Fragment() {
    private lateinit var permissionRequester: PermissionRequester

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        permissionRequester = rememberPermissionLauncher { result ->
            if (result.allGranted) startScan()
            else if (result.permanentlyDenied.isNotEmpty()) {
                PermissionCompat.openAppSettings(requireContext())
            }
        }
    }

    private fun requestCamera() {
        permissionRequester.launch(arrayOf(Manifest.permission.CAMERA))
    }
}
```

协程场景可写 `val result = permissionRequester.request(listOf(permission))`。结果只使用 `PermissionResult` 的 `allGranted`、`granted`、`denied`、`permanentlyDenied` 字段。

### 6.2 AppEventBus

真实包名：`com.swallow.fly.ext.event`。页面内事件优先使用 ViewModel `Channel`；仅少量跨页面领域事件使用 AppEventBus。

```kotlin
data class SessionExpired(val reason: String)

// 发布：best-effort
AppEventBus.post(SessionExpired("expired"))

// 生命周期绑定订阅
collectEvent<SessionExpired> { event ->
    showLoginRequired(event.reason)
}
```

需要可靠挂起发送时使用 `AppEventBus.emit(event)`；需要查看缓冲是否接收时使用 `tryPost(event): Boolean`。底层 `MutableSharedFlow<Any>` 容量为 64、无 replay，禁止广播无约束 `Any`。

### 6.3 DisplayExt / AppInfoExt

源码包名：`com.swallow.fly.ext`。这些扩展替代新代码对 `utilcodex` 的直接依赖：

```kotlin
val widthPx: Int = context.screenWidth
val heightPx: Int = context.screenHeight
val densityDpi: Int = context.screenDensityDpi
val title: String = context.appVersionName
val versionCode: Long = context.appVersionCode
val debug: Boolean = context.isAppDebug
val paddingPx: Int = context.dp2px(16)
```

真实签名包括：`dp2px(Float): Float`、`dp2px(Int): Int`、`sp2px(Float): Float`、`sp2px(Int): Int`、`px2dp(Float): Float`、`px2dp(Int): Int`、`px2sp(Float): Float`，以及 `screenWidth: Int`、`screenHeight: Int`、`screenDensityDpi: Int`、`appVersionName: String`、`appVersionCode: Long`、`isAppDebug: Boolean`。

### 6.4 EdgeToEdgeExt（现代沉浸式，替代 ImmersionBar）

源码包名：`com.swallow.fly.ext`（`EdgeToEdgeExt.kt`）。新项目仅依赖 `dream-whale` 即可使用，禁止新增 `ImmersionBar`：

```kotlin
// 签名：ComponentActivity.enableEdgeToEdgeCompat(...)
enableEdgeToEdgeCompat(
    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
    navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
    isAppearanceLightStatusBars = true, // 传 null 则由系统暗色模式自动决定
    isAppearanceLightNavigationBars = null
)
```

## 7. 黄金模板五：存储与路由

### 7.1 存储

- 同步兼容读写：`KVStore` / `MmkvKVStore`；新代码按 `spName` 使用隔离命名空间。
- 迁移与回滚：遵守 `MmkvSharedPreferencesAdapter` 镜像双写、逐 key 回读校验和 `FoundationConfig.kvBackend` 回滚开关。
- Room DAO 使用 `suspend`，数据库 schema 使用 `exportSchema=true`，版本变更必须提交显式 `Migration` 和行为测试；禁止 `fallbackToDestructiveMigration`。

```kotlin
@Dao
interface OrderDao {
    @Query("SELECT * FROM orders WHERE id = :id")
    suspend fun findById(id: String): OrderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(order: OrderEntity)
}
```

### 7.2 TheRouter

当前坐标为 TheRouter `1.4.0-rc1`，路由注解使用 `com.therouter.router.Route` 与 `com.therouter.router.Autowired`。

```kotlin
@Route(path = "/order/detail")
class OrderDetailActivity : AppCompatActivity() {
    @Autowired
    lateinit var orderId: String
}

// Activity：使用 navigation，不读取 navigator.intent
TheRouter.build("/order/detail")
    .withString("orderId", id)
    .withFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
    .navigation(this)

// Fragment：必须使用 createFragment<T>()
val fragment = TheRouter.build("/order/detail").createFragment<OrderDetailFragment>()

// Uri：TheRouter 1.4.0-rc1 没有 build(Uri)；使用底座门面
TheRouterCompat.build(uri).navigation(this)
```

硬规则：禁止 `@JvmField` 修饰 `@Autowired`；禁止 `TheRouter.build(uri)`；禁止 `navigation() as? Fragment`；禁止访问 `navigator.intent`。

## 8. 3.x → 4.x 平滑演进

4.0 计划在 `3.0.0-alpha11`（延续 alpha10 的 `foundation-legacy-compat` 独立剥离、`foundation-bom` 纯公网化、`flysdk:base` 脱钩、Hilt 细节收敛及目标 4 模块 100% 纯 Kotlin 化，并完成 Wave 11 工具链与依赖对齐）基础上，进一步下线 `foundation-legacy-compat` 兼容坐标、拆分 `swallow` 子模块、去除 `ManifestParser` 反射，并逐步切换 `kotlinx.serialization`。以下写法可直接或低成本过渡：

| 3.x 写法 | 4.x 预期 | 迁移成本 |
|---|---|---|
| `FoundationConfigContributor` + Hilt `@IntoSet` | 保持为模块间配置契约 | 0：继续使用 |
| `ModernActivity` / `ModernFragment` + UDF | 子模块移动但 API 保持 | 低：只改 import |
| `BaseUiStateViewModel` 的 `StateFlow`/`Channel` | UDF 核心模块 | 0：状态/事件边界不变 |
| `IRepositoryManager` 构造注入 + `safeApiFlow` | Repository/Network 子模块 | 低：按新 artifact 调整 import |
| `PermissionCompat` / `DisplayExt` / `AppInfoExt` | Android extension 模块 | 低：包名契约冻结后基本不变 |
| `AppEventBus` 强类型领域事件 | Event/Contracts 子模块 | 低：事件类与 `flowOf<T>()` 不变 |
| `KVStore` / `MmkvKVStore` + Room suspend DAO | Storage 子模块 | 低：只移除旧兼容实现 |
| TheRouter + routeMap 契约 | Route 子模块 | 低：保留 path、参数与 `createFragment<T>()` |
| `ConfigModule` / ManifestParser | 删除 | 3.x 新代码不得依赖，存量必须先迁移 |
| `foundation-legacy-compat` 直接 API | 删除 | 新项目 3.x 不得引用；老项目仅在显式双坐标迁移期使用，4.0 再移除 |
| Gson/反射 DTO | `kotlinx.serialization` | 中：新增 DTO 直接使用 `@Serializable`，存量按边界迁移 |

## 9. AI Agent Pre-Flight Checklist

在提交代码前，Agent 必须逐项给出可核验结果：

- [ ] 目标模块、包名、`MODULE.md`、`module-manifest.json` 和现有契约测试已读取。
- [ ] 新配置没有 `ConfigModule`/Manifest 反射，使用 `FoundationConfigContributor` + `@Binds @IntoSet`。
- [ ] 3.0.0-alpha12：配置未显式提供 `errorListener` 时默认委托 `ResponseErrorListenerImpl(errorMapper, errorDisplayStrategy)`，不再依赖 no-op；需要错误 Toast 时由宿主配置 `ToastErrorDisplayStrategy`。
- [ ] 3.0.0-alpha12：`printHttpLogLevel` 未显式设置时跟随 `isDebug`（release=NONE、debug=ALL），禁止把 release 默认改回 ALL；HTTP 日志统一走 `Timber.tag`，不得直接使用 `android.util.Log`。
- [ ] 3.0.0-alpha12：`dream-whale` 不自带全局 `@AppGlideModule` / `LibraryGlideModule`；图片拦截器仅由 `flysdk:base` 的 `FlyGlideModule` 或宿主唯一 `@GlideModule` 消费，不得重复注册。
- [ ] 新页面使用 `ModernActivity`/`ModernFragment`，Fragment 收集绑定 `viewLifecycleOwner`。
- [ ] UI 状态是不可变 `StateFlow`，一次性事件是 `Channel`；未用页面级 EventBus。
- [ ] Repository 使用 `@Inject constructor(rm: IRepositoryManager)`，异常走 `safeApiFlow`，没有 `HttpResult.Error`。
- [ ] 网络重试显式选择 `RetryPolicy.None` 或 `Idempotent`，没有盲目 `.retry(1)`。
- [ ] 权限使用 `PermissionCompat`，结果使用 `PermissionResult`；没有新增 `EasyPermissions`。
- [ ] 跨页事件是明确领域类型；没有将 UI 状态塞进 `AppEventBus` 的 `Any`。
- [ ] 存储使用 `KVStore`/Room suspend DAO，迁移有 schema 和行为测试，不使用 destructive migration。
- [ ] 路由没有 `navigator.intent`、`@JvmField` 或 `navigation() as? Fragment`，routeMap 可生成且 path 唯一。
- [ ] comp-android 双壳基线未增长（其他推广仓按仓自建基线）：`ConfigModule 0/0`、`GlobalConfigModule 0/0`、`EventBus 46/49`、`EasyPermissions 207/193`、`utilcodex 70/68`、`BaseActivity 73/72`、`BaseFragment 2/2`、`BaseViewModel 24/24`、重复文件 509；`smartfactory`/`LivestockFarmingHub` 不得套用这些专属数字。
- [ ] 新项目只声明 `foundation-bom` + `dream-whale`（或 `com.walle.mobile:base:3.0.0-alpha11`），未引入 `foundation-legacy-compat`；老业务项目（`comp-android`、`smartfactory`、`LivestockFarmingHub`）在各自 `app/build.gradle` 显式引入。
- [ ] `dream-whale`/legacy class 集合为 `283/27` 且交集为 0，`dream-whale` 与 `flysdk:base` POM 无 legacy 与老库污染，`foundation-bom` POM 0 命中 `com.walle.mobile`；目标 4 模块 `.java` 数为 0（未发布 `base` 模块 5 个历史 Java widget 不在其内）、`DaggerAppComponent*` clean 后或排除 `build/` 为 0；沉浸式使用 `enableEdgeToEdgeCompat`。
- [ ] `kapt=0`、ABI/Route/Storage/Room/M-1 契约、`android_lint`、`code-rules` 全部通过。
- [ ] diff、日志、测试输出和文档没有真实密钥、Token、密码或内网敏感配置。

**Agent 交付格式建议**：先给出“修改文件 → 契约影响 → 测试命令 → 结果 → 遗留风险”，再给代码 diff。没有证据的“应该可以”不算通过；编译器和契约测试才是最终裁判。
