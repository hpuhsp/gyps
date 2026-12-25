# 移动端 3.x 架构守卫规则文档

> 适用基线：当前有效已发布基线为 `gyps 3.0.0-alpha12`（发版 commit `df16495e8e58807173a3bd5e054c02e74d50e2d2`，Tag `3.0.0-alpha12` 对象 `f2cc348205d44198627b24b79eae5faac14a1496`，Maven Central `PUBLISHED` deployment `884703cc-7039-4b03-bdb3-31965270b162`，repo1 四坐标 13 产物 HTTP 200，单测 10+110+32=152）、`flysdk` `develop@1c5d37047968e04549c7d20a91c02ad445923e08`（squash `8beb8033`，MR `!14`，`com.walle.mobile:base:3.0.0-alpha12` package `55`，Tag `canary/3.0.0-alpha12` 对象 `b7b1d11a`，单测 43/43）、`sh-mob-zh-android/comp-android` `develop@d8c1661727b4eae994fe40343052b1d83f7af1c6`（squash `f8501203`，MR `!31`，Pipeline `18955` success，单测 105+39=144）；三仓合计单测 **339/339** 全绿。上一已发布基线 `3.0.0-alpha11`（`gyps@546e4b6`、`flysdk@b587a096`、`comp-android@18f4cf84`）作为历史记录保留。
>
> 目标：让 3.x 可以持续加功能，但架构债务只能“只减不增”。新代码必须沿现代契约写，存量代码按冻结基线逐步收敛；不以一次性大重构换取短期漂亮报表。

## 1. 守卫体系定位

3.x 守卫不是格式化工具，而是四层可执行契约：

1. **源码守卫**：禁止新代码引入已冻结的旧模式，保护包名、ABI、生命周期和安全边界。
2. **行为契约**：用 JVM/Android 单测验证配置安装、UDF 状态、网络失败、权限结果、事件过滤、Room/KV 迁移等行为。
3. **构建守卫**：`kapt=0`、KSP 产物、routeMap、双壳隔离和 M-1 Release 安全门禁必须可重复验证。
4. **CI 守卫**：GitLab pipeline 的 `android_lint` 与 `code-rules` 为合入门；任何守卫回归都阻断 MR。

### 1.1 当前门禁组件

| 层 | 测试/任务 | 责任 |
|---|---|---|
| gyps | `HiltArchitectureContractTest` | `FoundationConfig` 安装时序、Hilt 注入、`DaggerAppComponent` 空转移除、构造注入与 ABI 兼容 |
| gyps | `Wave6QualityContractTest` | 下载服务、资源关闭、MMKV 多进程、256KB 日志上限、R8 规则、`!!` 清零等质量契约 |
| gyps | `Wave7CapabilityContractTest` | `PermissionCompat`、`AppEventBus`、`DisplayExt`、`AppInfoExt`、`ConfigModule`/`ManifestParser` 弃用语义 |
| gyps | `Wave8CleanSplitContractTest` | 双独立坐标、POM 边界、Manifest 权限隔离、0 重复类、`EdgeToEdgeExt` 与 `PermissionRequester` 取消清理 |
| gyps | `Wave9PurifyContractTest` | `foundation-bom` POM 0 命中 `com.walle.mobile`、源码/manifest 无残留、`PermissionRequester.enqueue` `cancelled` 守卫、文案同步（4 项） |
| gyps | `Wave10PureKotlinAndHiltContractTest` | 目标 4 模块 0 `.java`、Hilt 3 处冗余 `@Provides` 移除、`AppDelegate`/示例 3 文件无 `@Singleton`、`AppComponent` 无 `@Component`/`@Singleton`/`@Component.Builder`、`AppDataBaseManager`/`LocalShareResource` companion `@Deprecated`、`Preconditions`/`AppManager`/`SSLSocketClient` 纯 Kotlin + `@JvmStatic` ABI（5 项） |
| gyps | `Wave12CoreFixesContractTest` | 默认响应错误监听委托 ErrorMapper+ErrorDisplayStrategy（禁回退 no-op）、OkHttp 5 内部 API 清理与 consumer rules 审计、`printHttpLogLevel` 随 `isDebug` 联动且显式优先、Timber 统一日志、`TimeoutCallAdapterFactory`/`DefaultErrorMapper`/`RequestInterceptor`/`DefaultFormatPrinter`/`CharacterHandler.xmlFormat` 健壮性、Glide `imageLoaderInterceptor` 归属边界、版本与文档同步（12 项） |
| flysdk | `Wave9BasePurifyContractTest` | `:base` 主源码 0 `utilcodex`/老库、5 处替换点源码断言、`:base` POM 0 命中 `foundation-legacy-compat` 与 `fastjson`（3 项） |
| comp-android | `ArchGuardrailContractTest`（`app` 与 `app-material` 各一份） | 双壳冻结基线、新代码禁增规则、声明式配置绑定、M-1/M-2/M-3 与重复文件基线 |
| comp-android | `RouteContractTest` | `routeMap.json` 存在、path 非空/唯一、`app=44`、`app-material=36` |
| CI | `android_lint` | Android lint、资源与 API 使用问题 |
| CI | `code-rules` | 代码守卫、凭据扫描、架构红线与确定性规则 |

Wave 12 的下游 CI Pipeline `18955` 为 `success`（216s，4 jobs success）；`comp-android` 两壳单测为 `105/105 + 39/39`。三仓 `3.0.0-alpha12` 合计 **339/339** 全绿（gyps 152、flysdk 43、comp 144）；上一版 Wave 11 的 Pipeline `18415` 与三仓 327/327 为历史基线。守卫测试实际类名是 **`ArchGuardrailContractTest`**，文档中简称“ArchGuardrailTest”时均指该实现，不另造类名。

### 1.1.1 Wave 12（`3.0.0-alpha12`）底座 P0/P1 修复守卫

Wave 12 在 Wave 11 工具链基线上修复底座 P0/P1 缺陷并新增 `Wave12CoreFixesContractTest`；`3.0.0-alpha12` 已正式发布（commit `df16495e`，Tag 对象 `f2cc3482`，Central deployment `884703cc-7039-4b03-bdb3-31965270b162` PUBLISHED，repo1 四坐标 13 产物 HTTP 200），必须守住以下约束：

- **错误监听默认不再静默**：`GlobalConfigModule.provideResponseErrorListener()` 未显式配置 `errorListener` 时默认委托 `ResponseErrorListenerImpl(config.errorMapper, config.errorDisplayStrategy)`，禁止回退 no-op `IDENTITY_ERROR_LISTENER`；显式 `responseErrorListener(...)` 始终优先，3.x 公共签名不变。
- **OkHttp 5 内部 API 与 consumer rules**：`CharacterHandler.kt` / `FastUtils.kt` 禁止 `import okhttp3.internal.and` 或其他 OkHttp 内部 API，统一纯 Kotlin 位运算；`consumer-rules.pro` 仅保留经 OkHttp 5.4.0 审计仍有效的 `okhttp3.internal.publicsuffix.PublicSuffixDatabase` 与 `okhttp3.internal.platform.ConscryptPlatform` 规则，无 `okhttp3.internal.and` 残留。
- **日志默认安全**：`FoundationConfig.Builder.printHttpLogLevel` 未显式指定时默认随 `isDebug` 联动（`isDebug=false → Level.NONE`，`isDebug=true → Level.ALL`），显式 `.printHttpLogLevel(...)` 始终覆盖且与调用顺序无关；`DefaultFormatPrinter` 禁止直接 `android.util.Log`，统一走 `Timber.tag(...)`；`BaseApplication.initLoggerConfig()` 必须使用 `initLogger(FoundationConfig.isDebugEnabled())`，`LoggerExt.initLogger` 默认值保持 `false`。
- **网络/日志健壮性**：`TimeoutCallAdapterFactory.get()` 先判 `if (getRawType(returnType) != Call::class.java) return null` 再调用 `retrofit.nextCallAdapter(...)`，`adapt()` 委托 `delegate.adapt(call)`；`DefaultErrorMapper` 覆盖 `SSLHandshakeException` / `SSLException` / `EOFException` / `java.text.ParseException`，HTTP/2 空 message 按状态码兜底 `服务器返回错误(<code>)`；`RequestInterceptor.printResult` 仅在 `(logResponse || handler != null)` 时 `SafeBodyBuffer.peek(256KB)`，`parseParams` 跳过 `body.isOneShot()` 且仅 `isForm(contentType)` 时执行 `URLDecoder.decode`；`DefaultFormatPrinter.logLines` 守卫 `lineLength == 0` 防除零；`CharacterHandler.xmlFormat` 启用 `XMLConstants.FEATURE_SECURE_PROCESSING`。
- **图片加载边界**：`FoundationConfig.imageLoaderInterceptor` 仅作为 `@ImageLoaderInterceptor` 限定符拦截器暴露；`dream-whale` 不自带全局 `@AppGlideModule`（由 `flysdk:base` 的 `FlyGlideModule` 或宿主唯一的 `@GlideModule` 消费），且不提供 `LibraryGlideModule`，避免与下游 `@AppGlideModule` / 自定义 Glide Registry 冲突，4.0 再统一装配方案。
- **版本与文档同步**：`gradle.properties`、根/子模块发布脚本默认回退、`module-manifest.json`（`branch` 保持 `develop`）、`LegacyCompatMarker.VERSION`、`foundation-bom` 约束与手册/守卫/兼容文档同步为 `3.0.0-alpha12`；`Wave12CoreFixesContractTest` 全绿。

Wave 12 已发布验证基线：gyps `foundation-contracts` **10/10**、`swallow` **110/110**、`foundation-legacy-compat` **32/32**（合计 **152/152**），`:app:compileDebugKotlin` / `:app:assembleRelease`（R8）成功、`kapt=0`、`DaggerAppComponent*=0`；Maven Central deployment `884703cc-7039-4b03-bdb3-31965270b162` **PUBLISHED**，repo1 四坐标 13 产物 HTTP 200、`foundation-bom-3.0.0-alpha12.pom` 0 命中 `com.walle.mobile`；flysdk MR `!14` 合入 `develop@1c5d3704`（Tag `canary/3.0.0-alpha12` 对象 `b7b1d11a`，package `55`，`:base` 43/43，POM 0 命中 `foundation-legacy-compat`/`fastjson`，匿名 pom/aar HTTP 200）；comp-android MR `!31` Pipeline `18955` success 合入 `develop@d8c16617`（`:app` 105/105 + `:app-material` 39/39，`kapt=0`、routeMap 44/36、M-1 通过，0 业务源码改动）；三仓合计 **339/339** 全绿。两仓 `master` 均未触碰。

### 1.2 Wave 12（`3.0.0-alpha12`）发布台账

| 仓库 | develop / MR / 发布标识 | 测试与门禁 |
|---|---|---|
| `gyps` | `df16495e8e58807173a3bd5e054c02e74d50e2d2`；Tag `3.0.0-alpha12`（对象 `f2cc3482`）；Central deployment `884703cc-7039-4b03-bdb3-31965270b162` `PUBLISHED` | `foundation-contracts` 10/10、`swallow` 110/110（含 `Wave12CoreFixesContractTest` 12 项）、`foundation-legacy-compat` 32/32（共 **152/152**）；`:app:compileDebugKotlin` / `:app:assembleRelease` R8 通过；目标 4 模块 0 `.java`、`DaggerAppComponent*` clean 后或排除 `build/` 为 0；`foundation-bom` POM 0 命中 `com.walle.mobile`（20 条公网约束）；repo1 四坐标 13/13 HTTP 200 |
| `flysdk` | `1c5d37047968e04549c7d20a91c02ad445923e08`（squash `8beb8033`）；MR `!14`；package `55`；Tag `canary/3.0.0-alpha12`（对象 `b7b1d11a`） | `:base` 43/43、`:app:compileDebugKotlin` 通过，`kapt=0`；POM 0 命中 `foundation-legacy-compat` 与 `fastjson`；匿名 pom/aar HTTP 200 |
| `comp-android` | `d8c1661727b4eae994fe40343052b1d83f7af1c6`（squash `f8501203`）；MR `!31`；Pipeline `18955` success | `:app` 105/105、`:app-material` 39/39（`--refresh-dependencies`）；双壳 lintDebug/assembleDebug 通过；`kapt=0`；routeMap `44/36`；M-1 门禁通过；0 业务源码改动 |

历史发布台账（上一基线 `3.0.0-alpha11`）：gyps `546e4b6a461b5f400f98ff14095c89c694665b4e`（Tag `3.0.0-alpha11` `b81ec0e8`，Central deployment `d302b4e1-042f-4f2a-bb2d-0c8e2a7ebd8c` PUBLISHED）、flysdk `b587a096bd2e9d966cc85435f24fa05a396f0425`（MR `!13`，package `54`，Tag `canary/3.0.0-alpha11`）、comp-android `18f4cf849a8f0a27bd6afa7e9809369eca44ec17`（MR `!30`，Pipeline `18415` success）。

### 1.3 Wave 11 工具链与核心依赖矩阵

| 组件 | 锁定版本 | 备注 |
|---|---|---|
| Kotlin (KGP) | **2.4.21** | 三仓根 `buildscript` 均显式 `classpath org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21`（覆盖 AGP 9.5.3 内置 2.2.10，匹配 Kotlin 2.4 元数据） |
| KSP | **2.3.16** | 最新稳定；全仓 `kapt=0` |
| lifecycle | **2.11.1** | 与 compileSdk 36 兼容 |
| startup-runtime | **1.2.0** | `foundation-bom` 约束 |
| navigation | **2.10.2** | 与 compileSdk 36 兼容 |
| MMKV | **2.5.0** | API / ProGuard / SO 专项核验兼容，`MmkvSharedPreferencesAdapter` 不变 |
| activity-ktx | **1.8.2（降级）** | 1.9.0+ Kotlin 重写使 `onNewIntent(Intent)` 非空，破坏 comp-android 现有 `Intent?` 重载；1.8.2 为零割裂最高稳定版 |
| core-ktx | **1.18.0（降级）** | 1.19.x/1.20.0 `minCompileSdk=37`；1.18.0 为 compileSdk 36 最高稳定版 |
| okhttp / logging-interceptor | **5.4.0（降级）** | `okhttp-android` 5.5.x `minCompileSdk=37`；5.4.0 为 compileSdk 36 最高稳定版 |
| glide / glide-ksp / okhttp3-integration | **5.0.7（降级）** | 5.0.9/5.0.10 `minCompileSdk=37`；5.0.7 为 compileSdk 36 最高稳定版 |

## 2. 双壳精确冻结基线

统计口径：`app/src/main` 与 `app-material/src/main` 下 `.kt/.java` 活代码，按 Wave 7/Wave 8 守卫测试的正则和去注释口径统计。数值是**上限/冻结值**，新代码不得使其增加。

| 守卫项 | `:app` | `:app-material` | 双壳规则 |
|---|---:|---:|---|
| `ConfigModule` 源码/清单出现次数 | **0** | **0** | 强制为 0；`android:value="ConfigModule"` 同样为 0 |
| `GlobalConfigModule` 直接引用行数 | **0** | **0** | 强制为 0；新配置走 `FoundationConfigContributor` |
| `EventBus` | **46** | **49** | 各壳不得超过对应值，合计不得超过 95 |
| `EasyPermissions` / `AfterPermissionGranted` | **207** | **193** | 各壳不得超过对应值，合计不得超过 400 |
| `utilcodex` / `com.blankj.utilcode` | **70** | **68** | 各壳不得超过对应值，合计不得超过 138 |
| `BaseActivity` 继承数 | **73** | **72** | 只减不增 |
| `BaseFragment` 继承数 | **2** | **2** | 只减不增 |
| `BaseViewModel` 继承数 | **24** | **24** | 只减不增 |
| 双壳同名 `.kt` 文件 | — | — | **509**，不得净增 |
| `observe(this` 旧基线 | — | — | 不得超过 648 |
| routeMap | **44** | **36** | path 非空、全局唯一、不得跨壳串入 |
| `dream-whale` / `foundation-legacy-compat` class 集合 | **283** | **27** | 两坐标交集必须为 **0**；新项目坐标不得携带 legacy 类 |
| `dream-whale`、`foundation-bom` 与 `flysdk:base` POM/Manifest 隔离 | **0** | — | `dream-whale` 与 `flysdk:base` POM 不得出现 `foundation-legacy-compat`、5 项老库（`eventbus`/`easypermissions`/`utilcodex`/`multidex`/`lifecycle-common-java8`）、`immersionbar`；`foundation-bom` POM 不得出现 `com.walle.mobile`；Manifest 仅留 `INTERNET` + `ACCESS_NETWORK_STATE`（剔除 5 项敏感权限） |

### 2.1 M-1 Release 安全冻结

- `:app:assembleRelease --dry-run` 在缺少 `COMP_AES_KEY_BASE64`、`COMP_MD5_SALT`、`COMP_LOGIN_AES_KEY` 时必须 fail-fast，不能带空配置继续构建。
- 源码、Gradle、Manifest、测试输出和文档禁止出现真实密钥字面量；只允许出现配置键名或受保护 provider 名称。
- `NoOpCryptoProvider` 在未配置真实加密策略时不得发送 AES 加密请求头；只有宿主显式注入有效 `CryptoProvider` 才能发送加密头。
- 守卫测试必须同时覆盖“缺密钥即阻断”和“NoOp 不发加密头”两条路径。

## 3. 红线：禁止新增

以下规则对新文件、新类、新方法和新业务分支立即生效；旧代码不得借新增调用点扩散。

| 红线 | 禁止行为 | 机器可检索信号 |
|---|---|---|
| 配置反射 | 新增 `ConfigModule`、Manifest `meta-data` 配置或 `ManifestParser` 反射路径 | `ConfigModule`、`android:value="ConfigModule"`、`Class.forName` |
| 可变全局配置 | 新增 `GlobalConfigModule` 直接调用、静态可变配置或启动顺序不明的 `FoundationConfig.current()` | `GlobalConfigModule`、静态 `var`、配置安装前读取 |
| 页面级 EventBus | 新页面使用 `org.greenrobot.eventbus` 传递 UI 状态/导航/一次性事件 | `EventBus`、`register`、`post` |
| 旧权限 API | 新代码使用 `EasyPermissions` 或 `AfterPermissionGranted` | 相关 import/注解 |
| utilcodex | 新代码直接调用 `com.blankj.utilcode` | `ToastUtils`、`ThreadUtils`、`ScreenUtils` 等旧入口 |
| 旧页面基类 | 新页面继续扩张 `BaseActivity`/`BaseFragment`/`BaseViewModel` | 新类继承旧基类 |
| 生命周期观察 | Fragment 使用 `observe(this)` 或在视图销毁后继续收集 | `observe(this`、未绑定 `viewLifecycleOwner` |
| 网络盲重试 | 新请求无幂等判断直接 `.retry(1)`，或吞掉异常后只返回空状态 | `.retry(1)`、`catch { handleError(it) }` |
| 路由误用 | 读取 `navigator.intent`，或将 `navigation()` 强转 Fragment | `navigator.intent`、`navigation() as? Fragment` |
| 凭据与加密 | 硬编码 AES key/salt、Release 允许空密钥继续打包 | base64/明文 key、绕过 M-1 |
| 下载/缓存 | 新增 `suspend ...: Call<ResponseBody>`、非 2xx 继续写文件，或直接绕过 `MmkvKVStore` 的策略边界 | `DownloadService`、`Call<ResponseBody>`、无 `use {}`、直接 `MMKV` |
| 资源与 ABI | 跨壳复制资源、修改公共包名/R、删除旧构造器而无迁移桥 | `com.swallow.fly.*`/`com.chivalrous.sdk.*` 破坏性变更 |
| 新项目坐标 | 新项目引入 `foundation-legacy-compat`，或通过旧库/旧 Manifest 权限污染 `dream-whale` / `flysdk:base`，或在 `foundation-bom` 引入内网私有坐标 | `foundation-legacy-compat`、`com.walle.mobile`、旧库坐标、5 项旧权限 |
| 沉浸式 API | 新代码使用 `ImmersionBar` | `enableEdgeToEdgeCompat` 未使用、`immersionbar` 新增 |

## 4. 存量处置：只减不增

存量旧代码不要求本轮全部重写，但每次改动必须满足：旧基线不增加、改动范围可定位、替换后契约测试仍绿。推荐替换映射如下：

| 存量模式 | 新功能唯一推荐入口 | 迁移边界 |
|---|---|---|
| `ConfigModule` / `ManifestParser` | `FoundationConfigContributor` + Hilt `@IntoSet` + `FoundationConfigBootstrap.installFromHilt` | 3.x 保留旧类并 `@Deprecated`；4.0 移除反射和兼容壳 |
| `EventBus` 页面事件 | `BaseUiStateViewModel` 的 `Channel<E>` | 页面内事件必须走 Channel；只有跨页面、少量、强类型领域事件才用 `AppEventBus` |
| `EventBus` 跨页面领域事件 | `AppEventBus.flowOf<T>()` + `collectEvent` | 禁止 `Any` 作为无约束业务载荷 |
| `EasyPermissions` | `PermissionCompat` / `rememberPermissionLauncher` | 新代码使用 `PermissionResult`，旧权限链路按页面渐进收敛 |
| `utilcodex` | `toastOnMain`、`DisplayExt`、`AppInfoExt`、`KVStore`、Jetpack | `foundation-legacy-compat` 过渡依赖保留，不向新代码暴露 |
| `BaseActivity` / `BaseFragment` | `ModernActivity<VB>` / `ModernFragment<VB>` | 只对新页面采用，不强迫存量页面批量重构 |
| `BaseViewModel` | `@HiltViewModel` + `BaseUiStateViewModel<S,E>` | 状态用 `StateFlow`，一次性事件用 `Channel` |
| 新项目依赖 | `foundation-bom` + `dream-whale`（或经由 `com.walle.mobile:base:3.0.0-alpha12`） | 严禁新增 `foundation-legacy-compat`（直连与经由 `flysdk:base` 均 100% 干净）；仅老业务项目在各自 `app/build.gradle` 显式引入 |
| `ImmersionBar` | `EdgeToEdgeExt.enableEdgeToEdgeCompat` | 新页面统一使用 Jetpack edge-to-edge；旧页面按页面迁移 |
| `BaseRepository` 字段注入 | `@Inject constructor(rm: IRepositoryManager)` | 3.x 保留旧字段/构造器 ABI；新代码一律构造注入 |
| Retrofit `suspend Call<ResponseBody>` | `suspend fun ...: ResponseBody` | 旧 `downloadFileCall(): Call<ResponseBody>` 仅兼容保留 |

## 5. 真实 API 契约速查

### 5.1 配置贡献者

源码包名：`com.swallow.fly.base.app.config`。

```kotlin
fun interface FoundationConfigContributor {
    fun configure(context: Context, builder: FoundationConfig.Builder)
    val priority: Int
        get() = 0
}
```

Hilt 绑定必须是 `Set<FoundationConfigContributor>`：

```kotlin
@Module
@InstallIn(SingletonComponent::class)
abstract class AppGlobalConfigurationModule {
    @Binds
    @IntoSet
    abstract fun bindGlobalConfiguration(
        implementation: GlobalConfiguration
    ): FoundationConfigContributor
}
```

> Wave 12（`3.0.0-alpha12`）起 `GlobalConfigModule.provideResponseErrorListener()` 在未显式配置时默认委托 `ResponseErrorListenerImpl(errorMapper, errorDisplayStrategy)`（不再回退 no-op）；`FoundationConfig.Builder.printHttpLogLevel` 未显式设置时默认随 `isDebug` 联动（false→NONE / true→ALL）；模板与守卫要求见 `docs/AI_AGENT_3X_TO_4X_HANDBOOK.md` §3。
>
> **跨代升级避坑（Wave 12 / `3.0.0-alpha12`）**：
> - **提示 A（ConfigModule → FoundationConfigContributor）**：老项目清空 Manifest `ConfigModule` 迁往 `FoundationConfigContributor`（`@IntoSet`）时，宿主必须按手册 §3.3 直接继承 `android.app.Application`，勿继续继承旧 `BaseApplication`；否则 `AppDelegate` 在 `attachBaseContext` 扫到空的 `ConfigModule` 列表后调用 `build()` 会抛缺少 BaseUrl 异常。
> - **提示 B（日志开关）**：老项目升级 `3.0.0-alpha12` 务必显式配置 `.isDebug(BuildConfig.DEBUG)`；默认 `isDebug=false` 会联动使 `printHttpLogLevel` 为 `NONE` 且 `BaseApplication.initLoggerConfig()` 走非 debug 日志策略，开发期 HTTP 与 Timber 日志会被关闭。

### 5.2 权限门面

源码包名：`com.swallow.fly.ext.permission`。

- `PermissionResult.from(requested, grants, shouldShowRationale)`：去重并区分 `granted`、`denied`、`permanentlyDenied`。
- `PermissionRequester.launch(Array<String>)`、`launch(List<String>)`：回调版。
- `suspend PermissionRequester.request(Array<String>)`、`request(List<String>)`：协程版。
- `ComponentActivity.rememberPermissionLauncher(onResult)` 与 `Fragment.rememberPermissionLauncher(onResult)`：必须在注册期调用。
- `PermissionCompat.appSettingsUri(packageName)`、`appSettingsIntent(context)`、`openAppSettings(context)`、`isPermissionGranted(context, permission)`。

### 5.3 强类型事件

源码包名：`com.swallow.fly.ext.event`。

- `AppEventBus.post(event: Any)`：best-effort、缓冲满可能丢弃。
- `AppEventBus.tryPost(event: Any): Boolean`：返回 `tryEmit` 结果。
- `suspend AppEventBus.emit(event: Any)`：可靠挂起发送。
- `inline fun <reified T : Any> AppEventBus.flowOf(): Flow<T>`：`filterIsInstance<T>()` 强类型过滤。
- `inline fun <reified T : Any> LifecycleOwner.collectEvent(minActiveState, collector): Job`：`repeatOnLifecycle` 收集。
- 底层是 `MutableSharedFlow<Any>(extraBufferCapacity = 64)`，无 replay。

### 5.4 扩展函数与属性

源码包名：`com.swallow.fly.ext`。

- `Context.dp2px(Float): Float`、`dp2px(Int): Int`、`sp2px(Float): Float`、`sp2px(Int): Int`。
- `Context.px2dp(Float): Float`、`px2dp(Int): Int`、`px2sp(Float): Float`。
- `Context.screenWidth: Int`、`screenHeight: Int`、`screenDensityDpi: Int`。
- `Context.appVersionName: String`、`appVersionCode: Long`、`isAppDebug: Boolean`。

## 6. CI 与本地执行门禁

### 6.1 必跑命令

```text
gyps:
  :foundation-contracts:test
  :swallow:testDebugUnitTest
  :foundation-legacy-compat:testDebugUnitTest
  scripts/publish-central-bundle.ps1 -RepoRoot <repo>   # 仓内打包/干跑校验；Central 上传仅经审批后另行执行

comp-android:
  :app:testDebugUnitTest
  :app-material:testDebugUnitTest
  :app:assembleRelease --dry-run                  # M-1 缺密钥必须 fail-fast
  :app:dependencyInsight --configuration debugCompileClasspath --dependency com.walle.mobile:base
```

### 6.2 合入条件

- `kapt` 任务计数为 0。
- `ArchGuardrailContractTest`、`HiltArchitectureContractTest`、`Wave6QualityContractTest`、`Wave7CapabilityContractTest`、`Wave8CleanSplitContractTest`、`Wave9PurifyContractTest`、`Wave9BasePurifyContractTest`、`Wave10PureKotlinAndHiltContractTest`、`Wave12CoreFixesContractTest` 全绿。
- `comp-android` 双壳 routeMap 仍为 `44/36`、同名 `.kt` 仍不超过 509（其他推广仓按仓自建基线，不套用该专属数字）。
- 基线计数全部满足上限，任何一项增长都阻断 MR。
- `android_lint` 与 `code-rules` success；凭据扫描不出现真实秘密。
- M-1 Release、ABI、Storage、Room Migration、双坐标 POM/Manifest/重复类契约均通过。

## 7. smartfactory / LivestockFarmingHub 推广模板

两个多仓项目接入时，先复制契约与守卫，不复制旧 `ConfigModule`。每个壳都应有自己的 contributor 和绑定模块，业务配置保持在业务仓，底座只提供接口与生命周期。

```kotlin
// package com.example.app
import android.app.Application
import android.content.Context
import com.example.app.BuildConfig
import com.swallow.fly.base.app.config.FoundationConfig
import com.swallow.fly.base.app.config.FoundationConfigBootstrap
import com.swallow.fly.base.app.config.FoundationConfigContributor
import com.swallow.fly.http.BaseUrl
import com.swallow.fly.http.crypto.NoOpCryptoProvider
import com.swallow.fly.http.error.DefaultErrorMapper
import com.swallow.fly.http.error.ToastErrorDisplayStrategy
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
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
            .cryptoProvider(NoOpCryptoProvider)
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class ExampleConfigurationModule {
    @Binds
    @IntoSet
    abstract fun bindConfiguration(
        implementation: GlobalConfiguration
    ): FoundationConfigContributor
}

@HiltAndroidApp
class ExampleApplication : Application() {
    override fun onCreate() {
        check(FoundationConfigBootstrap.installFromHilt(this)) {
            "FoundationConfig 安装失败：请检查 contributor 多绑定与 baseurl"
        }
        super.onCreate()
    }
}
```

模板使用 `https://example.invalid/` 与 `NoOpCryptoProvider` 作为无敏感信息的可编译示例；生产项目必须改为自己的受保护 BaseUrl/CryptoProvider，并通过 M-1 门禁。**`smartfactory` / `LivestockFarmingHub` 按仓自建基线**：首次接入时分别冻结本仓 routeMap 条数、重复文件数、`ConfigModule 0/0` 与存量守卫数字，不得套用 `comp-android` 专属的 `44/36`、`509`、`EventBus 46/49` 等数字；推广首轮必须保留各仓自建 routeMap 契约、M-1 门禁、`kapt=0`、Storage/Room Migration 和 ABI 契约测试。

## 8. 变更审查清单

- [ ] 新页面是否使用 `ModernActivity`/`ModernFragment` + `BaseUiStateViewModel`？
- [ ] 页面内事件是否为 `Channel`，跨页面事件是否为明确类型的 `AppEventBus`？
- [ ] 配置是否通过 `FoundationConfigContributor` 的 `@IntoSet` 绑定？
- [ ] 是否新增 `ConfigModule`、`ManifestParser`、`EventBus`、`EasyPermissions`、`utilcodex`、字段注入或 `navigator.intent`？
- [ ] `BaseRepository` 是否使用 `IRepositoryManager` 构造注入和 `safeApiFlow`？
- [ ] Retrofit 下载是否为 `suspend ...: ResponseBody`？
- [ ] 路由是否生成 routeMap，Fragment 是否使用 `createFragment<T>()`？
- [ ] 是否保持 509、46/49、207/193、70/68、73/72、2/2、24/24 全部不增长？
- [ ] 是否通过 M-1、ABI、Storage、Room Migration、lint、code-rules？

## 9. Wave 8 ~ Wave 11 双坐标、纯 Kotlin 化、Hilt 收敛与工具链对齐守卫

- **新项目彻底干净闭环规则**：新项目**严禁**引入 `foundation-legacy-compat`。现在不仅直连 `io.github.hpuhsp:dream-whale:3.0.0-alpha12` 的新项目干净，**即使经由 `flysdk:base`（`com.walle.mobile:base:3.0.0-alpha12`）创建的新企业项目也是 100% 彻底干净**（无 `foundation-legacy-compat` 传递、无 `utilcodex`/`EventBus`/`EasyPermissions`/`ImmersionBar`、无 5 项敏感 Manifest 权限）；新增 `foundation-legacy-compat` 直接依赖即阻断。
- **`foundation-bom:3.0.0-alpha12` 纯公网边界**：只管理公网坐标（gyps 自身三坐标 + 公网三方基础设施），彻底移除 `com.walle.mobile:base` 私有坐标（POM 0 命中 `com.walle.mobile`）。
- **`dream-whale:3.0.0-alpha12` 洁净边界**：彻底剥离 `foundation-legacy-compat`、5 项老库（`eventbus`/`easypermissions`/`utilcodex`/`multidex`/`lifecycle-common-java8`）、`immersionbar`、`org.apache.http.legacy`、`legacy.support.v4`、5 项敏感 Manifest 权限（仅留 `INTERNET` + `ACCESS_NETWORK_STATE`）、14 个老基类/危险壳类与对应 ProGuard 规则；`BaseApplication` 改继承 `android.app.Application`；`PermissionRequester.enqueue` 补齐 `cancelled` 守卫并完成取消与注销清理；Wave 12 修复默认错误监听、日志默认安全与网络健壮性。
- **`foundation-legacy-compat:3.0.0-alpha12` 显式背负**：`compileOnly project(':swallow')`（POM 不绑定 `dream-whale`），保包名承接 14 个老基类/壳类（`BaseActivity`/`BaseFragment`/`BaseLazyFragment`/`FastBaseActivity`/`BaseViewModel`/`NonStickyLiveData`/`BaseStateEvent`/`IActivity`/`IFragment`/`ViewBehavior`/`CustomProgressDialog`/`SSLSocketClient`/`storage.FoundationConfig`/`GlobalConfiguration`）、5 项老库 + `immersionbar`、5 项敏感 Manifest 权限与对应 ProGuard 规则；**仅由老业务项目（`comp-android`、`smartfactory`、`LivestockFarmingHub`）在各自 `app/build.gradle` 显式引入**。
- **Wave 10 Hilt 细节收敛守卫**：`AppModule` / `AppRoomModule` / `RepositoryModule` 3 处冗余 `@Provides` 禁止回流（统一走各自 `@Singleton @Inject constructor` / `@Inject constructor`）；`AppDelegate` 与示例 `app` 3 文件不得添加无效 `@Singleton`；`AppComponent` 保持无 `@Component`/`@Singleton`/`@Component.Builder`，`clean` 后或排除 `build/` 的全工作区 `DaggerAppComponent*` 生成文件数必须为 **0**；`AppDataBaseManager` / `LocalShareResource` 的 `companion object : SingletonHolderSingleArg` 保持 `@Deprecated`（保留 ABI 不删除）。
- **Wave 10 目标 4 模块 100% 纯 Kotlin 化守卫**：`Preconditions`、`AppManager`、`SSLSocketClient` 已全部转为 Kotlin（`@JvmStatic` 保留 ABI），目标 4 模块（`foundation-contracts`、`swallow`、`foundation-legacy-compat`、`app`）`.java` 源文件数必须为 **0**；未发布的 `base` 模块仍保留 5 个历史 Java widget（不在目标 4 模块范围）。
- **Wave 11 工具链与依赖守卫**：编译基线锁定 Kotlin 2.4.21（根 buildscript 显式 KGP 2.4.21）、KSP 2.3.16、AGP 9.5.3、Gradle 9.6.0、compileSdk 36；核心库锁定 lifecycle 2.11.1、startup 1.2.0、navigation 2.10.2、MMKV 2.5.0、activity-ktx 1.8.2、core-ktx 1.18.0、okhttp/logging-interceptor 5.4.0、glide/ksp 5.0.7。升级 activity-ktx 需先处理下游 `onNewIntent(Intent?)` 签名，或统一升 compileSdk 37；`flysdk:base` 禁止重新引入 `fastjson:1.2.48` 及其他 legacy 老库。
- **Wave 12 底座修复守卫（`3.0.0-alpha12`）**：`responseErrorListener` 默认委托不得回退 no-op；OkHttp 内部 API 仅限经审计的 consumer rules，源码禁止 `okhttp3.internal.and`；HTTP 日志默认随 `isDebug` 联动且统一走 `Timber.tag`；`DefaultErrorMapper` / `RequestInterceptor` / `TimeoutCallAdapterFactory` / `DefaultFormatPrinter` / `CharacterHandler.xmlFormat` 健壮性守卫由 `Wave12CoreFixesContractTest` 固化；`dream-whale` 不内置全局 `@AppGlideModule`/`LibraryGlideModule`，仅由 `flysdk:base` 的 `FlyGlideModule` 或宿主唯一 `@GlideModule` 消费 `imageLoaderInterceptor`。
- `dream-whale` 与 `foundation-legacy-compat` class 集合基线为 `283/27`，交集必须为 **0**；`dream-whale` 与 `flysdk:base` POM 不得出现 legacy 或老库污染。
- 新项目沉浸式统一使用 `com.swallow.fly.ext.enableEdgeToEdgeCompat()`（`EdgeToEdgeExt`），不得新增 `ImmersionBar`。

## 10. 配套文档

- [移动端 3.x 基础框架总纲](./MOBILE_FOUNDATION_README.md)
- [gyps × flysdk 合并与演进路线](./GYPS_FLYSDK_MERGE_AND_EVOLUTION.md)
- [3.x → 4.x AI Agent 标准化开发参考手册](./AI_AGENT_3X_TO_4X_HANDBOOK.md)

**规则结论：3.x 允许兼容，不允许扩散；允许加法式迁移，不允许把旧债务写进新代码；当前有效基线 `3.0.0-alpha12`（延续自 `3.0.0-alpha11` 起）无论直连 `dream-whale` 还是经由 `flysdk:base` 创建的新项目均 100% 彻底干净（且 `fastjson:1.2.48` 已彻底移除），目标 4 模块实现 100% 纯 Kotlin 化（0 `.java`；未发布 `base` 模块 5 个历史 Java widget 不在该范围），工具链与核心依赖锁定上述 Wave 11/12 矩阵；`3.0.0-alpha12`（Wave 12）已正式发布并在保持 3.x ABI 兼容前提下修复底座 P0/P1（默认错误监听、OkHttp 5 内部 API、日志默认安全、网络/日志健壮性与图片加载边界）。**
