# API 兼容性对照：`com.github.hpuhsp:gyps:1.4.5` → `io.github.hpuhsp:dream-whale:2.0.0-rc.1`

> ## 3.0.0-alpha12（Wave 12）终态增量说明（已发布，相对 3.0.0-alpha11）
>
> 当前有效终态为 `3.0.0-alpha12`；三仓已发布事实如下（`module-manifest.json` 的 `branch` 保持 `develop`）：
> - `gyps`：`3.0.0-alpha12`，发版 commit `df16495e8e58807173a3bd5e054c02e74d50e2d2`，附注 Tag `3.0.0-alpha12`（对象 `f2cc348205d44198627b24b79eae5faac14a1496`）；四坐标 `io.github.hpuhsp:{dream-whale, foundation-contracts, foundation-legacy-compat, foundation-bom}` 已于 Maven Central `PUBLISHED`（deployment `884703cc-7039-4b03-bdb3-31965270b162`，`repo1.maven.org` 四坐标 13 个核心产物全部 HTTP 200）；单测 `10 + 110 + 32 = 152` 全绿。
> - `flysdk`：`develop` = `1c5d37047968e04549c7d20a91c02ad445923e08`（squash `8beb8033`），MR `!14`，GitLab Package Registry project 30 package `55`（`com.walle.mobile:base:3.0.0-alpha12`，12 文件，匿名 pom/aar HTTP 200，POM 0 命中 `foundation-legacy-compat` 与 `fastjson`），附注 Tag `canary/3.0.0-alpha12`（对象 `b7b1d11a1edc4b3b77cad54fa2a2fce2fc9e43c5`）；`:base` 单测 `43/43`。
> - `comp-android`：`develop` = `d8c1661727b4eae994fe40343052b1d83f7af1c6`（squash `f8501203`），MR `!31`，CI Pipeline `18955` `success`（216s，4 jobs），`:app` `105/105` + `:app-material` `39/39` = `144/144`。
> - 三仓合计单测 **339/339** 全绿；以下为相对 `3.0.0-alpha11` 的兼容性增量，alpha11 发布事实保留在下方作历史对照。
>
> ### A. 底座 P0/P1 修复
> - **P0 网络错误默认可见**：`GlobalConfigModule.provideResponseErrorListener()` 未显式配置 `errorListener` 时不再回退 no-op `IDENTITY_ERROR_LISTENER`，改为默认委托 `ResponseErrorListenerImpl(config.errorMapper, config.errorDisplayStrategy)`（保留 `responseErrorListener(...)` 显式覆盖；3.x 公共签名不变，属行为修正）。
> - **P0 日志 / OkHttp 5 兼容**：移除 `CharacterHandler.kt`、`FastUtils.kt` 对 `okhttp3.internal.and` 的依赖，改为纯 Kotlin 位运算；审计 `consumer-rules.pro`，仅保留 OkHttp 5.4.0 仍有效的 `okhttp3.internal.publicsuffix.PublicSuffixDatabase` 与 `okhttp3.internal.platform.ConscryptPlatform` R8 规则，无 `okhttp3.internal.and` 残留。
> - **P0 日志默认安全**：`FoundationConfig.Builder.printHttpLogLevel` 未显式设置时默认随 `isDebug` 联动（`isDebug=false → RequestInterceptor.Level.NONE`，`isDebug=true → Level.ALL`），显式 `.printHttpLogLevel(...)` 始终优先；`DefaultFormatPrinter` 所有输出统一走 `Timber.tag(...)`（不再直接 `android.util.Log`）；`BaseApplication.initLoggerConfig()` 改为 `initLogger(FoundationConfig.isDebugEnabled())`，`LoggerExt.initLogger` 默认参数调整为 `false`。
> - **P1 网络与日志健壮性**：`TimeoutCallAdapterFactory.get()` 先判断 `if (getRawType(returnType) != Call::class.java) return null` 再委托 `retrofit.nextCallAdapter(...)`，`adapt()` 委托 `delegate.adapt(call)`；`DefaultErrorMapper` 新增 `SSLHandshakeException` / `SSLException` / `EOFException` / `java.text.ParseException` 映射，HTTP/2 空 message 按状态码兜底 `服务器返回错误(<code>)`；`RequestInterceptor.printResult` 仅在 `(logResponse || handler != null)` 时 `SafeBodyBuffer.peek(256KB)`，`parseParams` 跳过 `body.isOneShot()` 且仅 `isForm(contentType)` 时执行 `URLDecoder.decode`；`DefaultFormatPrinter.logLines` 守卫 `lineLength == 0` 防除零；`CharacterHandler.xmlFormat` 启用 `XMLConstants.FEATURE_SECURE_PROCESSING`。
> - **P1 图片加载边界**：`FoundationConfig.imageLoaderInterceptor` 仅通过 `@ImageLoaderInterceptor` 限定符暴露拦截器；`dream-whale` 不自带全局 `@AppGlideModule`（由 `flysdk:base` 的 `FlyGlideModule` 或宿主唯一的 `@GlideModule` 消费），亦不提供 `LibraryGlideModule`，避免与下游 `@AppGlideModule` / 自定义 Glide Registry 冲突，4.0 再统一装配方案；KDoc 与手册/守卫文档已显式说明。
>
> ### B. 公共 API / ABI、文档与跨代升级避坑
> - 3.x 公共包名、类/方法签名保持兼容；除上述默认行为修正外无删除或重命名；新增 `Wave12CoreFixesContractTest`（12 项）覆盖 P0/P1 修复与防回归断言。
> - 文档同步：`docs/AI_AGENT_3X_TO_4X_HANDBOOK.md` §3 黄金模板推荐 `.errorMapper(DefaultErrorMapper()) + .errorDisplayStrategy(ToastErrorDisplayStrategy(context))`（alpha12 默认自动装配进 `ResponseErrorListenerImpl(errorMapper, errorDisplayStrategy)`）；`.responseErrorListener(ResponseErrorListenerImpl(context))` 仅作模板内注释可选示例/兼容说明（旧构造器内部写死 `DefaultErrorMapper + ToastErrorDisplayStrategy`，且显式 `errorListener` 优先级更高，切勿与自定义 `errorMapper` 混用）；补充 `printHttpLogLevel` 与 `imageLoaderInterceptor` 边界；同步更新 `docs/GUARDRAIL_RULES_3X.md`、`docs/MOBILE_FOUNDATION_README.md`、`docs/GYPS_FLYSDK_MERGE_AND_EVOLUTION.md`、`README.md`；`module-manifest.json` 版本 `3.0.0-alpha12` 且 `branch` 保持 `develop`。
> - **跨代升级避坑提示 A（ConfigModule → FoundationConfigContributor）**：老项目清空 Manifest `ConfigModule` 迁往 `FoundationConfigContributor`（`@IntoSet`）时，宿主必须按手册 §3.3 直接继承 `android.app.Application`，勿继续继承旧 `BaseApplication`；否则 `AppDelegate` 在 `attachBaseContext` 扫到空 `ConfigModule` 列表调用 `build()` 会抛缺少 BaseUrl 异常。
> - **跨代升级避坑提示 B（alpha12 日志开关）**：老项目升级 `3.0.0-alpha12` 务必显式配置 `.isDebug(BuildConfig.DEBUG)`；默认 `isDebug=false` 会联动将 `printHttpLogLevel` 设为 `NONE` 且 `BaseApplication.initLoggerConfig()` 走非 debug 日志策略，开发期 HTTP 与 Timber 日志会被关闭。
>
> ### C. 验证基线（3.0.0-alpha12）
> - gyps 全量验证（`clean` 后）：`:foundation-contracts:test` **10/10**、`:swallow:testDebugUnitTest` **110/110**（含 `Wave12CoreFixesContractTest` 12 项）、`:foundation-legacy-compat:testDebugUnitTest` **32/32**，合计 **152/152** 全绿；`:app:compileDebugKotlin` 与 `:app:assembleRelease`（含 `minifyReleaseWithR8`）成功；`kapt` 任务 **0**、全工作区 `DaggerAppComponent*` 文件 **0**；目标 4 模块 `.java` 源文件仍为 0。
> - Maven Central 正式发布：`PUBLISHED`，deployment `884703cc-7039-4b03-bdb3-31965270b162`；repo1.maven.org 四坐标 13 个核心产物全部 HTTP 200，`foundation-bom-3.0.0-alpha12.pom` 5,143 bytes、`com.walle.mobile` **0 命中**、保持 20 条公网约束。
> - 下游零割裂：`flysdk` MR `!14`（base 43/43，package 55，POM 0 命中 `foundation-legacy-compat`/`fastjson`，`develop@1c5d3704`，Tag `canary/3.0.0-alpha12`）；`comp-android` MR `!31`（`:app` 105/105 + `:app-material` 39/39，CI Pipeline `18955` success，`develop@d8c16617`，0 业务源码改动，dependencyInsight 的 base/dream-whale/foundation-bom 均为 `3.0.0-alpha12`），两仓 `master` 均未触碰；三仓合计单测 **339/339** 全绿。

> ## 3.0.0-alpha11（Wave 11）历史增量说明（相对 3.0.0-alpha10，已由上方 3.0.0-alpha12 取代）
>
> `3.0.0-alpha11` 为上一已发布基线；以下为 Wave 11 历史增量记录，当前有效终态以顶部 `3.0.0-alpha12` 为准，Wave 10 及更早记录保留在下方作历史对照。
>
> ### A. 三仓基线与发布事实
> - `gyps`：`3.0.0-alpha11` 四坐标 `io.github.hpuhsp:{dream-whale, foundation-contracts, foundation-legacy-compat, foundation-bom}` 已于 Maven Central `PUBLISHED`（deployment `d302b4e1-042f-4f2a-bb2d-0c8e2a7ebd8c`）；`origin/develop` = `546e4b6a461b5f400f98ff14095c89c694665b4e`，附注 Tag `3.0.0-alpha11`（对象 `b81ec0e86fccaae577aeabe5ac5598c40468abb8`）；`master` 保持 `0de02b1de51e79add9ff0e6c071a736b5acf5c7a` 未触碰；repo1 四坐标 13 个核心产物全部 HTTP 200，`foundation-bom-3.0.0-alpha11.pom` 0 命中 `com.walle.mobile`（20 条公网约束）。
> - `flysdk`：`develop` = `b587a096bd2e9d966cc85435f24fa05a396f0425`（MR `!13`，Tag `canary/3.0.0-alpha11`，对象 `c407f4d6819550bc7123535ac4e40f35763fe418`）；`com.walle.mobile:base:3.0.0-alpha11` 已发布 GitLab Package Registry（project 30，package `54`，12 文件，匿名 pom/aar HTTP 200）；POM `foundation-legacy-compat` 与 `fastjson` 均 0 命中；源码 0 处 `com.alibaba.fastjson` 引用，已移除 `api(libs.fastjson)` 与 `fastjson = 1.2.48`；`:base` 43/43、`:app:compileDebugKotlin` 通过，`kapt=0`。
> - `comp-android`：`develop` = `18f4cf849a8f0a27bd6afa7e9809369eca44ec17`（MR `!30`，Pipeline `18415` `success`，400s）；`--refresh-dependencies` 下 `:app` 105/105 + `:app-material` 39/39，双壳 `lintDebug`/`assembleDebug` 通过，`kapt=0`、routeMap `44/36`、M-1 门禁通过，0 业务源码改动；`master` 保持 `d917ece26d8fa8dc54df7a186a26e0d023e96a69` 未触碰。
>
> ### B. Wave 11 工具链与核心依赖矩阵
>
> | 组件 | 锁定版本 | 说明 |
> |---|---|---|
> | Kotlin (KGP) | **2.4.21** | AGP 9.5.3 内置 Kotlin 默认 KGP 为 2.2.10（无法读取 Kotlin 2.4 元数据），gyps/flysdk/comp-android 根 `buildscript` 均显式加入 `org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21` |
> | KSP | **2.3.16** | Maven Central 最新稳定（无 2.4.x）；Hilt/Room/Glide/TheRouter KSP 全过 |
> | AGP / Gradle / JDK | **9.5.3 / 9.6.0 / 21** | compileSdk/targetSdk 36，minSdk 24，JVM target 17 |
> | lifecycle | **2.11.1** | 与 compileSdk 36 兼容 |
> | startup-runtime | **1.2.0** | `foundation-bom` 约束 |
> | navigation | **2.10.2** | 与 compileSdk 36 兼容 |
> | MMKV | **2.5.0** | 已核验 API/ProGuard/SO（arm64-v8a、x86_64）与 `MmkvSharedPreferencesAdapter` 兼容，无需代码改动 |
> | activity-ktx | **1.8.2（降级）** | 1.9.0 起 Kotlin 重写使 `ComponentActivity.onNewIntent(Intent)` 参数非空，破坏 comp-android 现有 `override fun onNewIntent(Intent?)`；1.8.2 是零割裂下最高可用稳定版 |
> | core-ktx | **1.18.0（降级）** | 1.19.x/1.20.0 AAR `minCompileSdk=37`；1.18.0 为 compileSdk 36 下最高稳定版 |
> | okhttp / logging-interceptor | **5.4.0（降级）** | `okhttp-android` 5.5.0/5.5.1 `minCompileSdk=37`；5.4.0 为 compileSdk 36 下最高稳定版；`foundation-bom` 引用已同步 |
> | glide / glide-ksp / okhttp3-integration | **5.0.7（降级）** | 5.0.9/5.0.10 AAR `minCompileSdk=37`；5.0.7 为 compileSdk 36 下最高稳定版 |
>
> ### C. Wave 11 兼容性边界与能力变更
> - **公共 API/ABI**：四坐标公共包名、类/方法签名、`foundation-legacy-compat` 双坐标边界均保持不变；无删除或重命名；`module-manifest.json` 的 `version` 与 `toolchain.{kotlin,ksp}` 同步为 `3.0.0-alpha11` / `2.4.21` / `2.3.16`，`branch` 保持 `develop`。
> - **降级说明**：compileSdk 36 维持不变，`activity-ktx` 1.8.2、`core-ktx` 1.18.0、`okhttp/logging-interceptor` 5.4.0、`glide/ksp` 5.0.7 均为满足“compileSdk 36 + 下游零源码改动”的最高可用稳定版；后续升 compileSdk 37 时可恢复目标版本 1.13.x / 1.20.0 / 5.5.1 / 5.0.10，但须同步适配 `onNewIntent(Intent)` 非空签名。
> - **MMKV 2.5.0**：`minCompileSdk=23`；SO 架构仍为 arm64-v8a/x86_64；`proguard.txt` 保留规则为 2.2.4 超集（新增 `onMMKVContentLoadSuccessfully` keep）；gyps 调用面全部 API（`getRootDir`/`initialize`/`mmkvWithID`/`encode`/`decode*`/`containsKey`/`allKeys`/`removeValueForKey`/`clearAll` 等）签名不变，仅 `reKey`/`checkReSetCryptKey`/`close` 修饰符变化且未被 gyps 使用。
> - **flysdk fastjson 移除**：`base` 不再通过 `api(libs.fastjson)` 传递 `com.alibaba:fastjson:1.2.48`；下游 `comp-android` 0 业务源码改动即通过全量测试与构建；如仍有下游隐式使用，需由该下游自行显式声明或迁移到 Gson/其他 JSON 方案。
>
> ### D. 验证基线（3.0.0-alpha11）
> - gyps：`:foundation-contracts:test` 10/10、`:swallow:testDebugUnitTest` 98/98、`:foundation-legacy-compat:testDebugUnitTest` 32/32（共 140/140）；`:app:compileDebugKotlin`、`:app:assembleRelease`（R8）通过；`kapt=0`；全工作区（含 `build/`）`DaggerAppComponent* = 0`；发布脚本干跑 bundle 711,932 bytes（4 POM 均 alpha11、0 `com.walle.mobile`）。
> - flysdk：`:base` 43/43、`:app:compileDebugKotlin` 通过、`kapt=0`；`base` 生成 POM 0 命中 `foundation-legacy-compat` 与 `fastjson`，版本 3 命中 `3.0.0-alpha11`。
> - comp-android：`:app` 105/105 + `:app-material` 39/39（`--refresh-dependencies`，11m32s）；双壳 `lintDebug`/`assembleDebug`（4m23s）；`kapt=0`；routeMap `44/36`；M-1 通过；dependencyInsight 解析 `base/bom/dream-whale` 均 `3.0.0-alpha11`、`okhttp 5.4.0`，无 `fastjson`。
> - 三仓合计仍为 **327/327** 全绿；Wave 11 未新增契约测试，仅同步工具链/依赖、版本断言与 POM fastjson 断言。
>
> ---
>
> ## 3.0.0-alpha10（Wave 10）增量说明（历史保留，相对 3.0.0-alpha04）
>
> 以下为 Wave 10 已验证的增量变化（当前有效终态已由上方 `3.0.0-alpha12` / 历史 `3.0.0-alpha11` 替代）。原有 `2.0.0-rc.1` / `3.0.0-alpha04` 记录保留在下方作历史对照。
>
> ### A. 坐标与发布边界
> - 四坐标保持 `io.github.hpuhsp:{dream-whale, foundation-contracts, foundation-legacy-compat, foundation-bom}`，`com.swallow.fly.*` 公共包名不变。
> - **`foundation-bom` 已移除公司内网私有坐标 `com.walle.mobile:base:3.0.0-alpha03` 约束**，当前只保留 **20 条公网 constraints**（gyps 三坐标 + `androidx.startup`/OkHttp/Retrofit/Room/MMKV/Hilt/Glide/TheRouter/EventBus）；生成 POM 0 命中 `com.walle.mobile`。`com.walle.mobile:base` 由 `flysdk` 独立发布并由业务 `libs.versions.toml` 声明。
> - `foundation-legacy-compat` 与 `dream-whale` 为双独立坐标：`dream-whale` 不再携带 `foundation-legacy-compat`、5 项老库、`immersionbar`、14 个老基类、5 项敏感 Manifest 权限与旧 ProGuard 规则；`foundation-legacy-compat` 以 `compileOnly project(':swallow')` 编译（发布 POM 不绑定 `dream-whale`），老项目须显式同时依赖两坐标。
>
> ### B. Hilt 收敛（Wave 5 + Wave 10；ABI 兼容）
> - Wave 5：`BaseApplication.attachBaseContext` 前置安装不可变 `FoundationConfig` 快照；新增 `FoundationConfigBootstrap`/`FoundationConfigHiltEntryPoint` 与 `@IntoSet` 声明式配置（保留旧 `ConfigModule`/`ManifestParser` 兼容壳）；`RequestInterceptor`、`GlobalHttpHandlerImpl`、`RepositoryManager` 改为构造注入；`BaseRepository` 新增 `IRepositoryManager` 构造注入 seam，旧字段注入兼容壳保留。
> - 移除 3 处冗余 `@Provides`（统一走各自 `@Singleton @Inject constructor` / `@Inject constructor`）：
>   - `AppModule.provideRepositoryManager`；
>   - `AppRoomModule.provideAppDataBaseManager`；
>   - `RepositoryModule.provideUserInfoRepository`（保留 `provideSharedPreferences`）。
>   （`AppModule` 保留 `GsonConfiguration` 接口；`AppRoomModule` 保留空模块壳；`RepositoryModule.provideSharedPreferences` 不变。）
> - 移除无效 `@Singleton`：`AppDelegate` 与示例 `app` 的 `GlobalConfiguration`/`HttpHandlerImpl`/`AppLifecycleImpl`。
> - `AppComponent`：移除 `@Component(modules = [GlobalConfigModule::class])`、`@Singleton` 与内部 `HiltFactory` 上的 `@Component.Builder`，避免 KSP 继续生成死代码 `DaggerAppComponent`；保留 `@Deprecated interface AppComponent` 与内部 `HiltFactory` 接口及 `@BindsInstance` 方法签名。`DaggerAppComponent*` 生成文件检验口径为 `clean` 后或排除 `build/` 的全工作区扫描（0 个）。
> - 双轨静态入口 `@Deprecated`：`AppDataBaseManager`、`LocalShareResource` 的 `companion object : SingletonHolderSingleArg` 及 `SingletonHolderSingleArg.getInstance` 标记 `@Deprecated("请通过 Hilt @Inject 获取单例，避免绕过 Hilt 图产生第二实例；4.0 移除")`，保留 ABI；`BaseRepository.@Deprecated @Inject lateinit var repositoryManager` 保留至 4.0。
>
> ### C. 纯 Kotlin 化（Wave 10；`@JvmStatic` 保留静态 ABI）
> - `Preconditions.java` → **`Preconditions.kt`**：`object Preconditions` + `@JvmStatic`；保留 `checkArgument`（3 重载）、`checkState`（3 重载）、`checkNotNull`（3 重载泛型）、`checkElementIndex`（2 重载）、`checkPositionIndex`（2 重载）、`checkPositionIndexes`、`format` 的签名/重载/异常消息语义与参数可空性。
> - `AppManager.java` → **`AppManager.kt`**：`class AppManager private constructor()` + `companion object`；`const val IS_NOT_ADD_ACTIVITY_LIST`、`@JvmStatic fun getInstance(): AppManager`；保留全部方法签名/可空性/重载（含 `killAll(Class[])`、`killAll(String[])`）与 `@Deprecated interface HandleListener`。
>   - **`AppManager.TAG`**：迁移为实例级 `@JvmField protected val TAG`（原 Java 源码即为实例 `protected final String TAG`，并非静态常量；保持实例级字段访问语义，无 ABI 破坏）。
> - `SSLSocketClient.java` → **`SSLSocketClient.kt`**（位于 `foundation-legacy-compat`）：`object SSLSocketClient` + `@JvmStatic` + `@Deprecated` + MITM/中间人安全警告 KDoc；保留 `getSSLSocketFactory`/`getHostnameVerifier`/`getTrustManager` 静态 ABI 与信任全证书行为（仅供兼容，禁止生产使用）。
> - “100% 纯 Kotlin 化”范围：4 个发布/示例目标模块（`foundation-contracts`、`swallow`、`foundation-legacy-compat`、`app`）`.java` 源文件为 **0**；未发布的 `base` 模块（`com.hsp.resource`，`published:false`）仍保留 5 个历史 Java widget（`BadgeView.java`、`MySegmentTabLayout.java`、`drop/{DropCover,DropFake,DropManager}.java`），不在该范围。
>
> ### D. Wave 6 ~ Wave 9 能力与质量增量（摘要）
> - **Wave 6 质量精炼**：`DownloadService`/`DownloadFileManager` 非 2xx/空 body 与资源关闭修复；MMKV 异常与 `kvMultiProcess`；请求日志限制 256KB；主源码 `!!` 清理（21→0）；R8 规则收窄与裸 `println` 清理；`DateUtils` 线程安全 `ThreadLocal` 缓存。
> - **Wave 7 现代能力（Additive）**：`PermissionCompat`/`PermissionRequester`（Jetpack `RequestMultiplePermissions`，结构化 `PermissionResult`、`openAppSettings`、取消/注销清理）；`AppEventBus` 强类型 `SharedFlow`；`DisplayExt`、`AppInfoExt`、`ToastExt.toastOnMain`；`ConfigModule`/`ManifestParser` 标 `@Deprecated`（保留反射逻辑，4.0 移除）。
> - **Wave 8 双坐标剥离**：新增/完善 `EdgeToEdgeExt.enableEdgeToEdgeCompat` 替代 `ImmersionBar`；`BaseApplication` 改继承 `android.app.Application`；`swallow` 5 项敏感权限与旧 ProGuard 规则迁入 `foundation-legacy-compat`；老基类契约测试迁入 legacy；`PermissionRequester` 取消/注销防死锁修复。
> - **Wave 9 收官净化**：`foundation-bom` 移除 `com.walle.mobile:base`；`PermissionRequester.enqueue` 入口/锁内补 `cancelled` 守卫；`module-manifest` 与 `LegacyCompatMarker` 文案更新为“仅保留 5 项老库 + immersionbar + 14 个老基类”；`flysdk:base` 消除 5 处 `utilcodex` 并移除 `foundation-legacy-compat` 传递（只发布干净单版 `com.walle.mobile:base`）。
>
> ### E. 验证基线（3.0.0-alpha10）
> - `:foundation-contracts:test` 10/10、`:swallow:testDebugUnitTest` 98/98、`:foundation-legacy-compat:testDebugUnitTest` 32/32（gyps 共 140/140）；`:app:compileDebugKotlin`、`:app:assembleRelease`（R8）通过；`kapt=0`；`DaggerAppComponent* = 0`（clean 后或排除 build/）。
> - `flysdk:base` 43/43（仅版本同步消费 alpha10）；`comp-android` 双壳 105/105 + 39/39（显式双坐标，0 业务源码改动）。
> - 新项目仅需 `foundation-bom` + `dream-whale`（或 `com.walle.mobile:base`）；老项目显式 `+ foundation-legacy-compat`。

---

> ## 以下为历史记录：2.0.0-rc.1 基线 / 3.0.0-alpha04（Wave 4）增量说明（保留作对照）


> ## 3.0.0-alpha04（Wave 4）增量说明（全部 Additive，零破坏）
>
> - **新增纯 Kotlin/JVM 模块** `io.github.hpuhsp:foundation-contracts`（`HttpResult`/`BaseResponse`/`HttpError`/`ErrorMapper`/`ErrorDisplayStrategy`/`CryptoProvider`/`NoOpCryptoProvider`/`RetryPolicy`/`KVStore`/`AsyncKeyValueStore`/`StorageNamespace`/`PagingUiState`/`ResponseErrorListener`），**包名不变**；`dream-whale` 通过 `api` 重导出，下游 `import` 零改动。
> - **新增兼容桥模块** `io.github.hpuhsp:foundation-legacy-compat`：承接从 `swallow` 的 `api` 收窄出来的过渡依赖（eventbus / easypermissions / utilcodex / timber / mmkv / room / glide / retrofit / therouter / multidex / lifecycle-common-java8 / viewmodel-savedstate / coroutines-android）；`swallow` 仍 `api` 依赖它，下游编译 classpath 不变。`swallow` 自身 `api` 行由 31 收敛到 15（含两个 project api）。
> - `com.swallow.fly.storage.FoundationConfig` 已 **@Deprecated** 并委托到 `com.swallow.fly.base.app.config.FoundationConfig`（含 `kvBackend` / `migrateFromSp`），旧 import 与调用写法继续可用。
> - `swallow` manifest **不再自动注册** 默认 `GlobalConfiguration`，并删除第三方默认地址兜底；新增可选声明式配置入口：Hilt `FoundationConfigHiltEntryPoint` + `FoundationConfigBootstrap.installFromHilt(app)`，以及 AndroidX App Startup `FoundationAppStartupInitializer`（manifest meta-data `com.swallow.fly.FOUNDATION_BASE_URL` / `FOUNDATION_IS_DEBUG`）。既有 `ConfigModule` + `ManifestParser` 路径保持兼容。
> - `CoroutineCallAdapterFactory` 标记 **@Deprecated**（仍保留注册，4.0 计划移除）；`FoundationConfig.Builder` 新增 `connectTimeoutMs/readTimeoutMs/writeTimeoutMs/callTimeoutMs`（默认 10/10/10/30s）；`RetryPolicy` 支持指数退避参数；`CryptoProvider` 新增 `VersionNegotiatingCryptoProvider`（默认兼容 V1）；`BaseUiStateViewModel` 新增可选 `SavedStateHandle` 构造重载，新增 `PagingUiState<T>` 模板；`swallow/consumer-rules.pro` 补齐 R8 规则。
> - `foundation-bom:3.0.0-alpha04` 统一约束 `dream-whale` / `foundation-contracts` / `foundation-legacy-compat` / `com.walle.mobile:base:3.0.0-alpha03` / `androidx.startup:startup-runtime:1.1.1`。


> 本文档由 LoopForge SOP 运行单 `gyps-flysdk-upgrade`（Milestone A）产出。
> 目标：让所有接入方在不改业务代码的前提下完成坐标升级；确需改动的地方逐条列出。
> 红线：本文不记录任何签名/发布凭据，也不包含任何内网地址。

## 1. 坐标与产物

| 项 | 旧 | 新 |
|---|---|---|
| Maven 坐标 | `com.github.hpuhsp:gyps:1.4.5`（JitPack） | `io.github.hpuhsp:dream-whale:2.0.0-rc.1`（本地 `mavenLocal`，暂不发远端） |
| 仓库 | JitPack | 本地联调阶段：`mavenLocal()`；后续正式发布仓库另行决策 |
| 发布渠道 | Bintray/JitPack 历史链路 | **本阶段只允许 `publishToMavenLocal`**，禁止远端发布 |

接入方需要替换：

```kotlin
// 旧
implementation("com.github.hpuhsp:gyps:1.4.5")
// 新
implementation("io.github.hpuhsp:dream-whale:2.0.0-rc.1")
```

## 2. 包名与入口

| 层 | 包名 | 状态 |
|---|---|---|
| 资源/UI 基类 | `com.hsp.resource` | **不变** |
| 多狀態/通用组件 | `com.hsp.msc` | **不变** |
| 航空级基础能力 | `com.swallow.fly` | **不变** |
| 示例 App | `com.swallow.gyps` | **不变**（仅示例，非库产物） |

结论：**Gradle 坐标变了，Java/Kotlin 包名没变**，因此业务代码里的 `import` 不需要改动。

## 3. 公共 API 变化清单

| 类别 | 变化 | 影响 | 处置 |
|---|---|---|---|
| 包名 | 无 | 无 | 无需改动 |
| 类/方法签名 | 本轮只做构建层现代化（AGP/Gradle/Kotlin/KSP），不改业务源码 | 无 | 无需改动 |
| 注解处理器 | Hilt/Room 走 KSP；ARouter 仍走 kapt | 生成物路径变化（`build/generated/ksp` / `build/generated/source/kapt`），不影响运行期 | 无需改动 |
| AndroidX | `enableJetifier` 关闭 | 若下游仍依赖非 AndroidX 的 support 库，需自行迁移 | 见《迁移指南》§4 |
| minSdk | 24（与 2.0 基线一致） | 低于 24 的接入方需评估 | 见《迁移指南》§5 |
| JVM 目标 | 17（字节码） | AGP 8 以下/旧 JDK 构建环境需升级 | 见《迁移指南》§6 |

## 4. 依赖矩阵（2.0.0-rc.1 基线）

| 类别 | 版本 |
|---|---|
| AGP | 9.5.3 |
| Gradle | 见 `MIGRATION_GUIDE.md` §2（以 Script Gate 实测为准） |
| Kotlin | 2.3.21 |
| KSP | 2.3.15 |
| Hilt | 2.60.1 |
| Room | 2.8.5 |
| Glide | 5.0.5 |
| Retrofit | 3.0.0 |
| OkHttp | 5.1.0 |
| Compile/Target SDK | 36（本机 SDK 平台为 `android-36.1`，见迁移指南 §2） |
| minSdk | 24 |
| JVM | 运行 JDK 21 / 字节码 17 |

## 5. 验证命令

```bash
# 单测 + 编译 + 本地发布（确定性门禁）
python script_gate.py --worktree <gyps 仓库> --jdk 21 \
  --tasks "assembleDebug,testDebugUnitTest,publishToMavenLocal" \
  --output verify-milestone-a.json

# 确认本地产物
ls ~/.m2/repository/io/github/hpuhsp/dream-whale/2.0.0-rc.1/
```

---

## 6. Phase 2 增量（`feat/sop-full-ksp-therouter`）

| 项 | `2.0.0-rc.1`（Phase 1） | Phase 2 |
|---|---|---|
| 路由 | `com.alibaba:arouter-api:1.5.2` + kapt | `cn.therouter:router` + `cn.therouter:apt`（KSP，门面在 swallow 模块） |
| 注解处理器 | Hilt/ARouter 走 kapt，Room/Glide 走 KSP | **全量 KSP，kapt = 0** |
| Kotlin | `org.jetbrains.kotlin.android` 插件 | AGP 9 Built-in Kotlin（无插件） |
| AGP 开关 | `builtInKotlin=false` / `newDsl=false` | 二者已删除（纯净模式） |
| Jetifier | `enableJetifier=true` | `false`（`android.arch.persistence.room:testing` 已换 AndroidX） |
| 公共 API | `ARouterManager.init/inject` | 签名不变，`ARouterManager.inject(target)` 新增；新增 `TheRouterCompat` |

**对下游（comp-android / smartfactory / LivestockFarmingHub）的影响**：`ARouterManager` 的调用点不需要改；直接调用 `ARouter` 的代码需替换为 `ARouterManager.build(path)` 或 `TheRouterCompat.build(uri)`，并遵守 Fragment / `@JvmField` 两条禁忌（见 `MIGRATION_GUIDE.md` §3.1）。

---

## 7. Phase 3 增量（`feat/sop-phase3-foundation`）

| 项 | `2.0.0-rc.1`（Phase 2） | Phase 3 |
|---|---|---|
| KV 后端 | 直接 `SharedPreferences`（`SH_omp` / `default_sp`） | `KVStoreFactory` → MMKV 主写 + 旧 SP 镜像双写，`FoundationConfig.kvBackend` 可回滚 |
| Room | `allowMainThreadQueries` + destructive 升级 | 去两者；`exportSchema=true` 产出 `schemas/1.json`；新增 suspend API（同步 API 保留） |
| 发布 | 仅 mavenLocal | 固定 `localStaging`（离线门禁）+ 条件远端仓（零凭据入库） |
| 公共 ABI | — | 全部保持：`LocalShareResource(SharedPreferences)`、`getLong=Long.MAX_VALUE`、`AppDataBaseManager(AppDataBase)`、`ARouterManager`、`TheRouterCompat` |

新增 `foundation-bom`（`io.github.hpuhsp:foundation-bom`）作为双核与基础设施的唯一版本约束入口，下游用 `platform(...)` 引入后无需再写版本号。
