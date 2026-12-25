# 移动端基础框架

> 本文档是 `gyps → flysdk → sh-mob-zh-android` 三层 Android 基础架构的技术总纲。内容以 Wave 12 `3.0.0-alpha12`（底座 P0/P1 修复 + 文档/契约同步；延续 Wave 11 工具链基线 Kotlin 2.4.21 / KSP 2.3.16 / AndroidX / OkHttp 5.4.0 / Glide 5.0.7 / MMKV 2.5.0 与目标 4 模块 100% 纯 Kotlin 化）最终已发布交付物、确定性门禁报告和审核结果为准；gyps 四坐标已在 Maven Central `PUBLISHED`（deployment `884703cc-7039-4b03-bdb3-31965270b162`），`flysdk` 已发布 `com.walle.mobile:base:3.0.0-alpha12`（package `55`，MR `!14`，`develop@1c5d3704`，Tag `canary/3.0.0-alpha12`），`comp-android` 已通过 MR `!31` / CI Pipeline `18955` 合入 `develop@d8c16617`；三仓合计 **339/339** 单测全绿。本文件不替代各仓库 API 文档、迁移指南或发布审批。

## 1. 架构总览

推荐采用“逻辑统一底座、物理模块化分治”模型：通过 BOM、公共契约和离线验证统一演进规则；通过独立 Maven artifact 保留编译边界、发布边界和下游兼容边界。

```mermaid
flowchart LR
    BOM["io.github.hpuhsp:foundation-bom:3.0.0-alpha12<br/>java-platform / public coords only / Central PUBLISHED"]
    GYPS["gyps<br/>:foundation-contracts → :swallow<br/>com.swallow.fly.*<br/>R: com.swallow.fly.R"]
    DREAM["io.github.hpuhsp:dream-whale:3.0.0-alpha12<br/>Maven Central / GPG signed / clean new-project coordinate"]
    FLY["sh-mob-flysdk<br/>:base<br/>com.chivalrous.sdk.*<br/>R: com.chivalrous.sdk.R"]
    BASE["com.walle.mobile:base:3.0.0-alpha12<br/>GitLab Package Registry / clean enterprise facade (0 legacy-compat)"]
    ZH["sh-mob-zh-android / comp-android"]
    APP[":app"]
    MAT[":app-material"]
    SMART["smartfactory<br/>(future multi-repo consumer)"]
    LIVE["LivestockFarmingHub<br/>(future multi-repo consumer)"]

    BOM -->|internal platform constraints| GYPS
    BOM -->|api(platform(...))| FLY
    BOM -->|implementation(platform(...))| APP
    BOM -->|implementation(platform(...))| MAT
    GYPS -->|published :swallow| DREAM
    FLY -->|published :base| BASE
    DREAM -->|api / compatibility contract| FLY
    BASE --> APP
    BASE --> MAT
    ZH --> APP
    ZH --> MAT
    BOM -. future platform consumer .-> SMART
    BASE -. future compatible base consumer .-> SMART
    BOM -. future platform consumer .-> LIVE
    BASE -. future compatible base consumer .-> LIVE

    classDef contracts fill:#0f766e,stroke:#5eead4,color:#fff,stroke-width:3px;
    classDef core fill:#7c3aed,stroke:#c4b5fd,color:#fff,stroke-width:3px;
    classDef foundation fill:#0369a1,stroke:#7dd3fc,color:#fff,stroke-width:3px;
    classDef app fill:#c2410c,stroke:#fdba74,color:#fff,stroke-width:3px;
    classDef consumer fill:#166534,stroke:#86efac,color:#fff,stroke-width:3px;
    class BOM contracts;
    class GYPS,DREAM core;
    class FLY,BASE foundation;
    class ZH,APP,MAT app;
    class SMART,LIVE consumer;
```

![gyps 核心库与三层架构全景图](./gyps-foundation-architecture-fullcolor.png)

### 1.1 依赖边界

| 层 | 产物与边界 | 说明 |
|---|---|---|
| Core | `gyps :foundation-contracts` + `:swallow` → `io.github.hpuhsp:dream-whale:3.0.0-alpha12` | 四件套中的 `:foundation-contracts` 是纯 Kotlin/JVM 契约层；`:swallow` 提供干净 Android 基础能力（Wave 12 修复默认错误监听、日志默认安全、OkHttp 5 内部 API 与网络健壮性；目标 4 模块 100% 纯 Kotlin 化，0 个 `.java` 源文件）。公共包名保持 `com.swallow.fly.*`，资源归属为 `com.swallow.fly.R`；四坐标已通过 GPG 签名与 Central Portal 校验并为 `PUBLISHED`（deployment `884703cc-7039-4b03-bdb3-31965270b162`），GitHub `develop` = `df16495e8e58807173a3bd5e054c02e74d50e2d2` 并带附注 Tag `3.0.0-alpha12`（对象 `f2cc348205d44198627b24b79eae5faac14a1496`）；工具链保持 Kotlin 2.4.21 + 根 buildscript KGP 2.4.21、KSP 2.3.16、lifecycle 2.11.1、startup 1.2.0、navigation 2.10.2、MMKV 2.5.0、activity-ktx 1.8.2、core-ktx 1.18.0、okhttp 5.4.0、glide 5.0.7；单测 `10+110+32=152`。 |
| BOM | `io.github.hpuhsp:foundation-bom:3.0.0-alpha12` | `java-platform`，**只管理公网坐标**（gyps 自身三坐标 + 公网三方基础设施），Wave 9 已彻底移除 `com.walle.mobile:base` 私有坐标（POM 0 命中 `com.walle.mobile`）；已在 Maven Central `PUBLISHED`。新项目只消费 BOM + `dream-whale`（或经由 `flysdk:base`），老项目才在各自 `app/build.gradle` 显式加 `foundation-legacy-compat`。 |
| Foundation | `sh-mob-flysdk :base` → `com.walle.mobile:base:3.0.0-alpha12` | 发布企业基础能力；通过 `api(platform(libs.foundation.bom))` 与 `api(libs.dream.whale)` 接入统一约束，公共包名为 `com.chivalrous.sdk.*`，资源归属为 `com.chivalrous.sdk.R`；已彻底移除 `api(libs.foundation.legacy.compat)` 与 0 引用 `fastjson:1.2.48`，Wave 12 升级消费 `gyps 3.0.0-alpha12` 并发布干净单版（GitLab Package Registry project 30 package `55`，Tag `canary/3.0.0-alpha12` 对象 `b7b1d11a`，回读 POM 0 命中 `foundation-legacy-compat` 与 `fastjson`，匿名 pom/aar HTTP 200），MR `!14` 已 squash 合入 `develop@1c5d37047968e04549c7d20a91c02ad445923e08`，`:base` 单测 `43/43`。 |
| Business shell | `comp-android :app`、`:app-material` | 使用 `implementation(platform(libs.foundation.bom))` 和单一 `com.walle.mobile:base:3.0.0-alpha12` 来源，并显式声明 `dream-whale` + `foundation-legacy-compat`（0 业务源码改动）；Wave 12 仅升级版本号（`flysdk`/`foundationBom`/`ThirdLibrarys/update` 均 `3.0.0-alpha12`），MR `!31` 已合并入 `develop@d8c1661727b4eae994fe40343052b1d83f7af1c6`（squash `f8501203`），CI Pipeline `18955` success，`:app` 105/105 + `:app-material` 39/39，`kapt=0`、routeMap `44/36`、M-1 门禁通过。 |
| Future consumers | `smartfactory`、`LivestockFarmingHub` | 本阶段未修改，仅作为多仓融合回归对象；后续按 BOM + base artifact 接入，保持公共 API、路由和存储契约。 |

### 1.2 兼容原则

- `api` 只暴露下游编译确实需要的契约；实现细节使用 `implementation` 隔离。
- 不合并 `gyps` 与 `flysdk` 的物理源码，不改公共包名、资源归属和既有 API 签名。
- BOM 统一版本，不让业务模块散落硬编码版本号。
- `smartfactory`、`LivestockFarmingHub` 的接入必须以独立验证分支和离线门禁证明兼容后再推进。

## 2. 技术框架六大支柱

### 2.1 现代化构建与纯 AGP 9 工具链

最终实证矩阵如下：

| 能力 | 锁定版本/开关 |
|---|---|
| Android Gradle Plugin | `9.5.3` |
| Gradle | `9.6.0` |
| Kotlin | `2.4.21`，AGP 9 Built-in Kotlin + 根 `buildscript` 显式 KGP `2.4.21` |
| KSP | `2.3.16` |
| AndroidX 核心 | lifecycle `2.11.1`、startup-runtime `1.2.0`、navigation `2.10.2`、activity-ktx `1.8.2`、core-ktx `1.18.0` |
| 存储 / 网络 / 图片 | MMKV `2.5.0`、OkHttp `5.4.0`、Glide `5.0.7` |
| JDK / JVM target | JDK `21` / JVM `17` |
| SDK | `compileSdk 36` / `minSdk 24` |
| 构建开关 | `newDsl=true`、`enableJetifier=false`、`nonTransitiveRClass=true`、`kapt=0` |

所有注解处理器走 KSP；构建不依赖 `kapt`、旧 Kotlin Android 插件或 Jetifier 兼容路径。每次升级必须重新运行离线 `assembleDebug`、`testDebugUnitTest`、ABI/路由/存储契约门禁。

Wave 11 在 compileSdk 36 与下游零割裂约束下做了 4 项降级并留证：activity-ktx 锁 `1.8.2`（1.9.0 起 Kotlin 重写使 `onNewIntent(Intent)` 非空，破坏 `comp-android` 现有 `Intent?` 重载）；core-ktx 锁 `1.18.0`（1.19.x/1.20.0 `minCompileSdk=37`）；okhttp/logging-interceptor 锁 `5.4.0`（`okhttp-android` 5.5.x `minCompileSdk=37`）；glide/ksp 锁 `5.0.7`（5.0.9/5.0.10 `minCompileSdk=37`）。此外 AGP 9.5.3 默认内置 KGP 2.2.10 无法读取 Kotlin 2.4 元数据，gyps/flysdk/comp-android 根 `buildscript` 均显式加入 `org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21`。

### 2.2 依赖注入与路由

- Hilt `2.61`，KSP 编译器。
- TheRouter `1.4.0-rc1`，KSP 处理器；应用壳按条件应用 TheRouter plugin，library 模块只接入 router 与 KSP apt。
- `TheRouterInjects` 本身是进程级静态集合，若复用 classloader 可能造成多壳生成物污染；构建脚本通过独立 classloader 加载并清理它，才形成 classloader 级隔离。
- `ARouterManager` / `TheRouterCompat` 是兼容门面；业务模块通过门面访问路由，不直接扩散底层实现。
- 页面跳转使用 `.withFlags()`；Fragment 创建使用 `.createFragment()`；路由参数禁止使用 `@JvmField`，保持 Kotlin 属性与生成契约稳定。
- `app` 与 `app-material` 各自生成并校验 route contract；当前测试矩阵为 app 44 项、app-material 36 项，禁止跨壳 route 污染。

### 2.3 持久化四泳道

#### Room：核心缓存与业务离线库

- `AppDataBase` 保持 v1，数据库名 `fly_cache.db`，`exportSchema=true`，基线文件 `schemas/1.json`。
- 移除 `allowMainThreadQueries` 与 `fallbackToDestructiveMigration`。
- 保留原同步 API，同时增加 `suspend` 双轨：DAO 的 `insertSuspend` 等方法，以及 `AppDataBaseManager.saveSuspend/getSuspend/deleteSuspend`。
- `OfflineDatabase` / `MaterialOfflineDatabase` 使用显式 Migration；`MaterialOfflineDatabase` 的 `MIGRATION_1_2` 保留数据、生成唯一 `offlineId`、设置 `localStatus=0`，并安全处理 `qualityDate` 与缺失旧表。
- Schema 文件进入 KSP 输出和审查范围，禁止用 Suppress 或 destructive migration 掩盖数据风险。

#### KV：Strategy + Adapter + Facade

- Strategy：`KVStore`、`SpKVStore`、`MmkvKVStore`。
- Facade：`KVStoreFactory`、`StorageNamespace`、`FoundationConfig`。
- Adapter：`MmkvSharedPreferencesAdapter` 将 MMKV 后端与旧 SharedPreferences 契约衔接，使用镜像双写和按 `spName` 隔离。
- MMKV `2.5.0` 在 `BaseApplication.attachBaseContext` 中提前、幂等初始化；Wave 11 已核验 2.5.0 的 API、ProGuard（保留规则为 2.2.4 超集）与 SO（arm64-v8a/x86_64 集合一致）与 `MmkvSharedPreferencesAdapter` 100% 兼容；需要回滚时将 `FoundationConfig.kvBackend` 切到 `LEGACY_SP_ONLY`。
- `dev_id.xml` 保持独立，不与迁移泳道混用。
- 适配器必须保持 AOSP 行为：逐 key 异常隔离、`clear().put(k,v)` 语义、类型 marker 过滤、迁移逐 key 回读校验后才写迁移标记。

#### Async KV：渐进式异步接口

`AsyncKeyValueStore` 与 `BlockingAsyncKeyValueStore` 提供 DataStore 演进接口。它们与当前 KV 后端解耦，先建立可离线测试的契约，再逐业务迁移。

### 2.4 网络与图片

- Retrofit `3.0.0`。
- OkHttp `5.4.0`（Wave 11 最高兼容 compileSdk 36 稳定版；5.5.x 的 `okhttp-android` 要求 compileSdk 37）。
- Coroutines 按 BOM/Version Catalog 统一约束。
- Glide `5.0.7`，使用 KSP；`GypsGlideModule` 与 `FlyGlideModule` 位于示例宿主/业务壳，不属于 `dream-whale`/`base` 发布 artifact 的公共 API。
- Phase 3.5 的 `ModernActivity` 为 `by viewModels()` 增加 `api(androidx.activity:activity-ktx)`（Phase 3.5 原为 1.8.1；Wave 11 对齐至 1.8.2，受 compileSdk 36 与下游零割裂约束未升 1.13.1）；该依赖扩张已纳入发布面与下游版本对齐检查。
- Wave 11 同步对齐 lifecycle `2.11.1`、startup-runtime `1.2.0`、navigation `2.10.2`、core-ktx `1.18.0`（详见 §2.1 矩阵）。
- 网络、图片和缓存实现不得越过模块 API 边界直接依赖业务壳资源。

### 2.5 云端 Maven 与安全交付

`gyps` 四坐标（`dream-whale`、`foundation-contracts`、`foundation-legacy-compat`、`foundation-bom`）的 `3.0.0-alpha12` 已完成 GPG 签名、Central Portal 校验并正式 `PUBLISHED`，deployment `884703cc-7039-4b03-bdb3-31965270b162`（repo1 四坐标 13 个核心产物全部 HTTP 200，`foundation-bom` POM 0 命中 `com.walle.mobile`）。`flysdk :base:3.0.0-alpha12` 已进入 GitLab Package Registry package `55`，MR `!14` 已 squash 合入 `develop@1c5d37047968e04549c7d20a91c02ad445923e08`（Tag `canary/3.0.0-alpha12`）；`comp-android` MR `!31` 已合并入 `develop@d8c1661727b4eae994fe40343052b1d83f7af1c6`，CI pipeline `18955` 全绿。源码和制品状态现已一致，且包仓匿名只读不改变源码仓私有性。

```text
FOUNDATION_MAVEN_URL
FOUNDATION_MAVEN_USER
FOUNDATION_MAVEN_PASSWORD
```

上述变量仅允许通过环境变量或受保护的 provider 注入；空 URL 时不注册远程仓库。发布流程使用 `maven-publish` 与固定 `localStaging`，任何凭据不得进入 Git、Gradle properties、日志或 MR 描述。正式云端发布前必须由负责人确认仓域、版本策略、凭据轮换和回滚策略。

### 2.6 质量护栏与 AI-Agent-Friendly 资产

每个发布模块应携带机器可读的最小上下文：

```text
MODULE.md
module-manifest.json
route-contracts/
schemas/
```

离线契约测试至少覆盖：

| 契约 | 目标 |
|---|---|
| ABI | 公共类、构造器、方法签名、常量和包名不意外变化 |
| Route | 路由路径、参数、Fragment 创建和多壳隔离可验证 |
| Storage | SharedPreferences 行为、MMKV 双写、迁移与回滚可验证 |
| Room Migration | Schema、显式 Migration、数据保留和缺失表场景可验证 |

Phase 3 门禁为 3 个隔离 worktree 全部 `exit 0`，离线测试共 129 项（gyps 16、flysdk 13、comp-android 100）。Phase 3.5 在此基线上新增 MVVM/UDF 契约后为 184 项（gyps 50、flysdk 24、comp-android 110）。Wave 8 alpha08 为 315/315；Wave 9 alpha09 为 322/322；Wave 10 `3.0.0-alpha10` 新增 `Wave10PureKotlinAndHiltContractTest`（5 项）；Wave 11 `3.0.0-alpha11` 三仓合计 **327/327**（历史基线）；Wave 12 `3.0.0-alpha12` 新增 `Wave12CoreFixesContractTest`（12 项）并保持全套门禁全绿，实测 gyps `10+110+32=152`、flysdk `43`、comp `105+39=144`，三仓合计 **339/339** 全绿；目标 4 模块（`foundation-contracts`/`swallow`/`foundation-legacy-compat`/`app`）`.java` 源文件彻底归零（0 个）、`DaggerAppComponent*` clean 后或排除 `build/` 为 0、`kapt=0`、routeMap `44/36`、R8 release 与 M-1 Release 安全门禁均通过，且 `dream-whale` 与 `foundation-legacy-compat` 0 重复类、`foundation-bom` POM 0 命中 `com.walle.mobile`、`flysdk:base` POM 0 命中 `foundation-legacy-compat` 与 `fastjson`。

## 3. 模块职责与接入约束

### 3.1 Core `gyps`

`gyps` 提供通用网络、存储、图片、MVVM 基座及基础 Android 能力。Wave 8/Wave 9 将 `dream-whale` 清理为新项目干净核心坐标，并在 `3.0.0-alpha09` 完成收官净化；Wave 10（`3.0.0-alpha10`）进一步完成 **Hilt 细节收敛**（移除 `AppModule`/`AppRoomModule`/`RepositoryModule` 3 处冗余 `@Provides`、清理 `AppDelegate` 与示例 `app` 3 文件无效 `@Singleton`、移除 `AppComponent` `@Component`/`@Singleton`/`@Component.Builder` 消除死代码 `DaggerAppComponent` 生成、`AppDataBaseManager`/`LocalShareResource` `companion object : SingletonHolderSingleArg` 标 `@Deprecated`）与 **目标 4 模块 100% 纯 Kotlin 化**（`Preconditions`/`AppManager`/`SSLSocketClient` 全部转为 Kotlin 并以 `@JvmStatic` 保留 ABI，`foundation-contracts`/`swallow`/`foundation-legacy-compat`/`app` `.java` 源文件归零）。老项目兼容内容迁入 `foundation-legacy-compat`，保留原包名与迁移边界。新增 `EdgeToEdgeExt.enableEdgeToEdgeCompat` 替代 ImmersionBar；Wave 7 的 `PermissionCompat`、`AppEventBus`、`DisplayExt`、`AppInfoExt` 与 `ToastExt.toastOnMain` 能力继续保持。Wave 11（`3.0.0-alpha11`）对齐 Kotlin 2.4.21 / KSP 2.3.16 与最新稳定核心依赖（见 §2.1）；Wave 12（`3.0.0-alpha12`）修复默认错误监听、日志默认安全、OkHttp 5 内部 API 与网络/日志健壮性，新增 `Wave12CoreFixesContractTest` 12 项，保持公共 API、包名与 ABI 不变。

### 3.2 Foundation `flysdk`

`flysdk :base` 在 `dream-whale` 之上提供企业基础能力，Wave 12 发布干净单版坐标 `com.walle.mobile:base:3.0.0-alpha12`（GitLab Package Registry project 30 package `55`，MR `!14`，`develop@1c5d37047968e04549c7d20a91c02ad445923e08`（squash `8beb8033`），Tag `canary/3.0.0-alpha12` 对象 `b7b1d11a`，源码 0 引用 `fastjson:1.2.48`，回读 POM `foundation-legacy-compat` 与 `fastjson` 均 0 命中，匿名 pom/aar HTTP 200）。Wave 9 已消除 `:base` 内仅剩的 5 处 `utilcodex` 调用并**彻底移除 `api(libs.foundation.legacy.compat)`**（回读 POM 0 命中 `foundation-legacy-compat`）。因此，**即使经由 `flysdk:base`（`com.walle.mobile:base:3.0.0-alpha12`）创建的新企业项目也是 100% 彻底干净**（无 `foundation-legacy-compat` 传递、无 `utilcodex`/`EventBus`/`EasyPermissions`/`ImmersionBar`、无 5 项敏感 Manifest 权限）。`FlyGlideModule` + `ImageLoader` 统一 Glide KSP 产出，R8 consumer rules 已随库发布；`:base` 单测 **43/43**，`kapt=0`，`:app:compileDebugKotlin` 通过。

### 3.3 Business shells `comp-android`

`sh-mob-zh-android` / `comp-android` 的 `:app` 与 `:app-material` 是业务壳，不复制基础库源码。两个壳各自接入 BOM 和同一 `com.walle.mobile:base` artifact，分别维护资源、路由和业务离线数据库契约。Wave 12 中 `comp-android` 仅升级 `flysdk`/`foundationBom`/`ThirdLibrarys/update` 至 `3.0.0-alpha12`（业务源码 0 改动），MR `!31` 合入 `develop@d8c16617`（squash `f8501203`），CI Pipeline `18955` success，`:app` 105/105 + `:app-material` 39/39，`kapt=0`、routeMap `44/36`、M-1 门禁通过。

## 4. 快速接入

### 4.1 新项目接入 BOM 与基础库

1. 在 `settings.gradle`/仓库策略中配置已批准的 Maven 仓库；本地联调只使用 `mavenLocal()` 或 `localStaging`，不把开发机路径提交到仓库。
2. 在业务壳使用（**新项目严禁引入 `foundation-legacy-compat`**）：

   ```kotlin
   dependencies {
       implementation(platform(libs.foundation.bom))
       implementation(libs.dream.whale)
   }
   ```

   - 新项目直连 `foundation-bom` + `dream-whale` 或经由企业门面 `foundation-bom` + `com.walle.mobile:base:3.0.0-alpha12` 起步均 **100% 彻底干净**（无 `foundation-legacy-compat` 传递、无 `utilcodex`/`EventBus`/`EasyPermissions`/`ImmersionBar`、无 5 项敏感 Manifest 权限），沉浸式统一使用 `com.swallow.fly.ext.enableEdgeToEdgeCompat()`（`EdgeToEdgeExt`，替代 `ImmersionBar`）。
   - `foundation-legacy-compat` 仅由老业务项目（`comp-android`、`smartfactory`、`LivestockFarmingHub`）在各自 `app/build.gradle` 显式引入，用于承接迁出的 14 个老基类/壳类与 5 项老库 + `immersionbar`。

3. 只有发布基础库、且确实需要把版本约束传递给消费者时，才使用 `api(platform(libs.foundation.bom))`；业务壳默认使用 `implementation(platform(...))`。
4. 路由通过 `TheRouterCompat` 门面接入，补充 `route-contracts/` 和模块 `MODULE.md`。
5. 存储接入必须声明 `StorageNamespace`，禁止在业务模块新增裸 `getSharedPreferences`；Room 必须导出 schema 并使用显式 Migration。

### 4.2 本地联调顺序

依赖发布顺序必须与层级一致：

```text
gyps:    publishToMavenLocal
         publishAllPublicationsToLocalStagingRepository
    ↓
flysdk:  publishToMavenLocal
         publishAllPublicationsToLocalStagingRepository
    ↓
comp:    clean assembleDebug testDebugUnitTest
```

本地发布只用于联调和门禁验证，不等于云端发布。远程 Maven 发布需要单独的审批和安全配置。

### 4.3 提交前检查

```text
./gradlew clean assembleDebug testDebugUnitTest
./gradlew publishToMavenLocal
```

同时检查 ABI、route contract、Room schema/migration、存储回滚和凭据扫描；结果必须由确定性脚本记录，不能以“本地看起来能跑”替代。

## 5. 禁止事项

- 禁止修改 `master`/`develop` 或在未审批时自动合并；升级在隔离分支和 Draft MR 中进行。
- 禁止把 Maven、签名、Nexus 或环境凭据写入代码、Gradle properties、日志、文档或提交历史。
- 禁止重新引入 `kapt`、`allowMainThreadQueries`、`fallbackToDestructiveMigration`、裸 `getSharedPreferences` 或隐式 destructive migration。
- 禁止通过 Suppress、关闭门禁或删除测试来掩盖 API、路由、数据迁移和资源类型错误。
- 禁止改变 `com.swallow.fly.*`、`com.chivalrous.sdk.*` 等既有公共包名、资源归属和公共签名；废弃 API 必须提供明确迁移路径。
- 禁止让下游项目直接依赖基础库内部实现、跨模块访问对方 `R` 或绕过 `TheRouterCompat`。
- `smartfactory` 与 `LivestockFarmingHub` 在接入前必须各自建立验证分支，完成多仓融合、路由、KSP、存储和 AGP 兼容门禁。

## 6. 交付状态

本架构文档对应 Wave 12 `3.0.0-alpha12` 终态交付：`:foundation-contracts` 10/10、`:swallow` 110/110（含 `Wave12CoreFixesContractTest` 12 项）、`:foundation-legacy-compat` 32/32、flysdk `:base` 43/43、comp `:app` 105/105 + `:app-material` 39/39；当前已核实测试合计 **339/339** 全绿。四坐标均已在 Maven Central `PUBLISHED`（deployment `884703cc-7039-4b03-bdb3-31965270b162`，repo1 四坐标 13 产物 HTTP 200），`base:3.0.0-alpha12` 已进入 GitLab Package Registry（package `55`，MR `!14`，Tag `canary/3.0.0-alpha12`，0 命中 `foundation-legacy-compat` 与 `fastjson`）；工具链对齐 Kotlin 2.4.21 / KSP 2.3.16 / OkHttp 5.4.0 / Glide 5.0.7 / MMKV 2.5.0；目标 4 模块 `.java` 源文件彻底归零（0 个）；`smartfactory`/`LivestockFarmingHub` 接入仍属于后续受控流程。

## 7. Phase 3.5 MVVM 与现代 UDF 双轨

Phase 3.5 采用“原位修复 + 可选新增”的双轨策略：存量页面继续使用既有 API 签名，新页面可按需采用 UDF，不强迫下游一次性重构。

### 7.1 存量基类的零破坏修复

- `NonStickyLiveData` 以全局投递水位消除 `LiveData` 粘性重放；`BaseViewModel` 保留 `pageStateEvent`、`failure` 与 `ViewBehavior` 既有签名。
- `BaseFragment` 使用 `viewLifecycleOwner` 观察页面状态；`_binding = null` 移至 `onDestroyView()`；通过 `isViewBindingAvailable`/`withBinding` 守卫异步回调；`dismissLoadingDialogSafely` 负责安全释放 loading。
- `BaseRepository` 保留 Hilt 注入路径，增加可替换的 `ErrorHandler` seam 与 `safeApiFlow`（IO 调度、异常捕获、`HttpResult.Failure` 发射）。

### 7.2 新页面的 UDF 基类

- `BaseUiStateViewModel<S,E>`：不可变 `StateFlow<S>` 表示可重放状态，`Channel<E>` 表示一次性事件。
- `ModernActivity<VB>`：提供 `repeatOnLifecycle(STARTED)` 收集扩展与 ViewBinding 生命周期约定；具体 Hilt 宿主负责 `@AndroidEntryPoint`。
- `ModernFragment<VB>`：严格以 `viewLifecycleOwner` 收集流，并在 `onDestroyView()` 释放 binding。
- flysdk `BaseResultMappers` 提供 `BaseResult` 与 `HttpResult` 的显式转换；`BaseResultException` 用于非空结果契约失败。

## 8. 版本与发布口径（alpha03 历史基线）

- alpha03 最终基线为 `io.github.hpuhsp:dream-whale:3.0.0-alpha03`、`io.github.hpuhsp:foundation-bom:3.0.0-alpha03`（Maven Central `PUBLISHED`）与 `com.walle.mobile:base:3.0.0-alpha03`（GitLab Package Registry）。
- Maven Central 发布规范：本地 staging 打包与四坐标 POM/sources/javadoc/签名完整性校验统一使用仓内 [`scripts/publish-central-bundle.ps1`](../scripts/publish-central-bundle.ps1)；Central Portal 上传只经审批后显式执行上传流程。GPG 条件签名、POM 元数据与凭据只从环境变量/受保护 Gradle provider 注入，凭据永不入库。
- 三仓联调不再使用历史 `phase3.patch` 流程，直接基于各仓 `develop` 的 `3.0.0-alpha12` 版本与 `gradle/libs.versions.toml` 对齐，按 §4.2 本地联调顺序执行。

## 9. 3.0.0-alpha12（Wave 12 底座 P0/P1 修复与三仓同步）最终审查与验证基线

### 9.1 三仓最终状态

| 仓库 | 版本与合入状态 | 门禁实证 |
|---|---|---|
| gyps | 四坐标 `3.0.0-alpha12`；发版 commit `df16495e8e58807173a3bd5e054c02e74d50e2d2`；附注 Tag `3.0.0-alpha12`（对象 `f2cc348205d44198627b24b79eae5faac14a1496`） | Maven Central deployment `884703cc-7039-4b03-bdb3-31965270b162` 为 `PUBLISHED`（repo1 四坐标 13 个核心产物 HTTP 200）；`:foundation-contracts` 10/10、`:swallow` 110/110（含 `Wave12CoreFixesContractTest` 12 项）、`:foundation-legacy-compat` 32/32（共 152/152）全绿；`:app:compileDebugKotlin` / `:app:assembleRelease` R8 通过；目标 4 模块 `.java` 为 0，`DaggerAppComponent*` clean 后或排除 `build/` 为 0；`foundation-bom` POM 0 命中 `com.walle.mobile`，`dream-whale` POM 0 污染。 |
| flysdk | `com.walle.mobile:base:3.0.0-alpha12`；MR `!14` squash 合入 `develop@1c5d37047968e04549c7d20a91c02ad445923e08`（squash `8beb8033`）；Tag `canary/3.0.0-alpha12`（对象 `b7b1d11a`） | GitLab Package Registry project 30 package `55`（12 文件，匿名 pom/aar HTTP 200，回读 POM 0 命中 `foundation-legacy-compat` 与 `fastjson`）；`:base` 43/43、`:app:compileDebugKotlin` 通过，`kapt=0`；0 业务源码改动。 |
| comp-android | MR `!31` 已合并入 `develop@d8c1661727b4eae994fe40343052b1d83f7af1c6`（squash `f8501203`），CI Pipeline `18955` success | `:app` 105/105 + `:app-material` 39/39 = 144/144（`--refresh-dependencies`）；双壳 lintDebug/assembleDebug 成功；`kapt=0`，routeMap `44/36`，M-1 门禁通过；dependencyInsight base/dream-whale/foundation-bom 均 `3.0.0-alpha12`。 |

Wave 12 `3.0.0-alpha12` 当前已核实测试合计 **339/339**（`10 + 110 + 32 + 43 + 105 + 39`）全绿。不仅直连 `dream-whale` 的新项目干净，**即使经由 `flysdk:base`（`com.walle.mobile:base:3.0.0-alpha12`）创建的新企业项目也是 100% 彻底干净**；`foundation-legacy-compat` 仅由老业务项目（`comp-android`、`smartfactory`、`LivestockFarmingHub`）在各自 `app/build.gradle` 显式引入；`foundation-bom` 只管理公网坐标。上一基线 `3.0.0-alpha11` 的三仓 327/327 与发布事实作为历史记录保留。

> **口径说明（3.0.0-alpha12 终态，延续 alpha11 工具链与纯 Kotlin 化口径）**
> - **“100% 纯 Kotlin 化”范围**：指 4 个发布/示例目标模块（`foundation-contracts`、`swallow`、`foundation-legacy-compat`、`app`）源码 `.java` 文件为 0；未发布的 `base` 模块（`com.hsp.resource`，`published:false`）仍保留 5 个历史 Java widget（`BadgeView.java`、`MySegmentTabLayout.java`、`drop/{DropCover,DropFake,DropManager}.java`），不在本轮纯 Kotlin 化范围内。
> - **`DaggerAppComponent* = 0` 检验口径**：执行 `./gradlew clean` 后的工作区构建产物，或排除 `build/` 与 `.git/` 后的全工作区文件扫描；未 clean 的历史 `build/` 可能残留旧 kapt 时代缓存，不应作为源码/生成物统计口径。
> - **推广基线口径**：`smartfactory` / `LivestockFarmingHub` 的 routeMap、重复文件、存量守卫数字按仓自建（首次接入时各自冻结），不得套用 `comp-android` 专属的 `44/36`、`509`、`EventBus 46/49` 等基线数字。

### 9.2 P0/P1 架构治理

- `Builder`：`FoundationConfig` 是不可变配置快照，取代 `GlobalConfigModule` 的可变静态状态；旧入口保留以维持 ABI。
- `Strategy`：`ErrorMapper`/`ErrorDisplayStrategy` 默认 `NoOp` 去除网络层 Toast 耦合；`CryptoProvider` 外置协议配置；`RetryPolicy` 区分不重试与幂等重试。
- `SafeBodyBuffer` 仅用于 256KB Debug 日志预览；真实加解密读取完整 body。F-1 的 >1.2MB 请求/响应回归在双壳均通过。
- `Facade + KSP`：`FlyGlideModule` 与 `ImageLoader` 统一迁入 flysdk:base，comp 移除空转 Glide KSP；`ARouterManager.isDebug` 改由 `FoundationConfig.isDebug` 提供；KV 初始化完成空 context 修复。
- `UDF`：`DeviceRunRecordActivity` 与 `CountersignedFragment` 落地 `BaseUiStateViewModel`、`ModernActivity`/`ModernFragment`、`safeApiFlow`；`ArchGuardrailContractTest` 冻结双壳 509 个同名 Kotlin 文件基线，并禁止 EventBus、`observe(this)`、硬编码密钥和盲重试新增。
- `Wave 5 Hilt`：`BaseApplication.attachBaseContext` 前置安装 `FoundationConfig`，移除 `DaggerAppComponent` 冷启动空转；`GlobalHttpHandlerImpl` 增加 `@ApplicationContext`，移除可变 Builder provider 的 `@Singleton`，`RequestInterceptor` 改为构造注入，`BaseRepository` 增加 `IRepositoryManager` 构造注入 seam；新增 Hilt 架构契约测试，保留旧 ABI 兼容壳。
- `Wave 6 质量精炼`：修复 `DownloadService`/`DownloadFileManager` 的 Retrofit 签名、资源关闭、非 2xx/空 body 回调挂死；MMKV 异常统一收窄为 `Exception` 并支持 `kvMultiProcess`；请求日志限制 256KB；清除主源码 `!!`（21→0），清理宽泛 R8 规则与裸 `println`。
- `Wave 7 能力与守卫`：新增 `PermissionCompat`/`PermissionRequester`、`AppEventBus` 强类型 `SharedFlow`、`DisplayExt`、`AppInfoExt`、`ToastExt.toastOnMain`；`ConfigModule`/`ManifestParser` 以 `@Deprecated` 引导迁移；`ArchGuardrailContractTest` 冻结双壳存量基线，新增能力契约 9 项，且 `kapt=0`。
- `Wave 8 双独立坐标`：`dream-whale` 彻底不携带 `foundation-legacy-compat` 与老库/旧权限/危险基类；`foundation-legacy-compat` 以 `compileOnly project(':swallow')` 承接 14 个老基类、5 项老库、`immersionbar`、5 项旧 Manifest 权限和对应 ProGuard 规则；`EdgeToEdgeExt.enableEdgeToEdgeCompat` 替代 ImmersionBar，`PermissionRequester` 取消与注销清理完成。
- `Wave 9 收官净化（3.0.0-alpha09）`：`foundation-bom` 彻底移除 `com.walle.mobile:base` 私有坐标（POM 0 命中 `com.walle.mobile`），只管理公网坐标；`PermissionRequester.enqueue` 补齐 `cancelled` 守卫；`flysdk :base` 消除 5 处 `utilcodex` 并彻底移除 `api(libs.foundation.legacy.compat)`，只发布 1 个干净版 `com.walle.mobile:base:3.0.0-alpha09`（POM 0 命中 `foundation-legacy-compat`）；`comp-android` 升 `3.0.0-alpha09`、移除重复 `RetrofitUrlManager.getInstance().with(builder)` 及废弃未引用的历史 `base/` 目录。
- `Wave 10 Hilt 细节收敛与纯 Kotlin 化（3.0.0-alpha10）`：移除 `AppModule` / `AppRoomModule` / `RepositoryModule` 3 处冗余 `@Provides`（走各自 `@Singleton @Inject constructor` / `@Inject constructor`）；清理 `AppDelegate` 及示例 `app` 3 文件（`GlobalConfiguration`、`HttpHandlerImpl`、`AppLifecycleImpl`）无效 `@Singleton`；移除 `AppComponent` `@Component`/`@Singleton`/`@Component.Builder` 消除死代码 `DaggerAppComponent*` 生成（clean 后或排除 `build/` 全工作区 0 个）；`AppDataBaseManager` / `LocalShareResource` 的 `companion object : SingletonHolderSingleArg` 标 `@Deprecated`（保留 ABI）；`Preconditions`、`AppManager`、`SSLSocketClient` 全部转为 Kotlin（`@JvmStatic` 保留 ABI），目标 4 模块（`foundation-contracts`、`swallow`、`foundation-legacy-compat`、`app`）`.java` 源文件彻底归零（0 个）。
- `Wave 11 工具链与核心依赖对齐（3.0.0-alpha11）`：Kotlin 2.4.21（根 `buildscript` 显式 KGP 2.4.21）、KSP 2.3.16、lifecycle 2.11.1、startup-runtime 1.2.0、navigation 2.10.2、MMKV 2.5.0；在 compileSdk 36 与下游零割裂约束下将 activity-ktx 锁在 1.8.2、core-ktx 锁在 1.18.0、okhttp/logging-interceptor 锁在 5.4.0、glide/ksp 锁在 5.0.7；flysdk 移除 0 引用 `fastjson:1.2.48` 并发布 package 54，三仓验证仍为 327/327 全绿。
- `Wave 12 底座 P0/P1 修复与三仓同步（3.0.0-alpha12）`：默认错误监听不再静默（委托 `ResponseErrorListenerImpl(config.errorMapper, config.errorDisplayStrategy)`）、移除 `okhttp3.internal.and` 并审计 OkHttp 5.4.0 consumer rules、`printHttpLogLevel` 默认随 `isDebug` 联动（false→NONE/true→ALL）且显式覆盖优先、`DefaultFormatPrinter` 统一 Timber、`BaseApplication`/`LoggerExt` 日志默认安全、`TimeoutCallAdapterFactory`/`DefaultErrorMapper`/`RequestInterceptor`/`CharacterHandler.xmlFormat` 健壮性补齐、`dream-whale` 不内置全局 `@AppGlideModule`/`LibraryGlideModule` 的边界文档化；gyps 单测 `10+110+32=152`，flysdk `base` 43/43（package `55`，MR `!14`），comp `:app` 105/105 + `:app-material` 39/39（MR `!31`，Pipeline `18955` success），三仓 **339/339** 全绿。

### 9.3 最终审查与已知边界

当前综合评分为 **8.6 / 10**，对应 `gyps 3.x` 零割裂上限；决策为冻结 `gyps 3.x`，暂不拆包破冰。后续非阻断项：4 处遗留 `Glide.with`、双壳 509 文件共享化、Wave 4 的 `easypermissions`/`mmkv-static` API 收窄，以及 `smartfactory`/`LivestockFarmingHub` 在 `3.0.0-alpha12` 基线上的推广接入。新项目禁止引入 `foundation-legacy-compat`（直连 `dream-whale` 与经由 `flysdk:base` 均 100% 干净）；`ManifestParser` 去反射和 `swallow` 进一步拆包留待 `4.0.0` 路线。

本文只记录 `BuildConfig` 与受保护 provider 的配置名，不包含任何真实密钥、Token 或密码。

## 10. gyps 核心库设计实现与架构特点

### 10.1 四件套职责

```mermaid
flowchart TB
    BOM[":foundation-bom<br/>java-platform / 统一版本矩阵"]
    CONTRACTS[":foundation-contracts<br/>纯 Kotlin/JVM 契约层"]
    SWALLOW[":swallow / dream-whale<br/>干净 Android 基础实现"]
    LEGACY[":foundation-legacy-compat<br/>compileOnly swallow / 显式兼容坐标"]
    DOWNSTREAM["新项目(仅 BOM + dream-whale) / 老项目(显式双坐标)"]

    BOM -->|constraints| CONTRACTS
    BOM -->|constraints| SWALLOW
    BOM -->|constraints| LEGACY
    CONTRACTS -->|api 重导出<br/>保持原包名| SWALLOW
    LEGACY -.->|compileOnly / 保包名承接 14 老类| SWALLOW
    SWALLOW -->|新项目唯一必引| DOWNSTREAM
    LEGACY -->|老项目显式声明| DOWNSTREAM
    BOM -->|platform 约束| DOWNSTREAM

    classDef bom fill:#b45309,stroke:#fbbf24,color:#fff,stroke-width:3px;
    classDef contract fill:#0f766e,stroke:#5eead4,color:#fff,stroke-width:3px;
    classDef core fill:#6d28d9,stroke:#c4b5fd,color:#fff,stroke-width:3px;
    classDef compat fill:#be123c,stroke:#fda4af,color:#fff,stroke-width:3px;
    classDef consumer fill:#166534,stroke:#86efac,color:#fff,stroke-width:3px;
    class BOM bom;
    class CONTRACTS contract;
    class SWALLOW core;
    class LEGACY compat;
    class DOWNSTREAM consumer;
```

1. **`:foundation-contracts`**：`java-library` + Kotlin/JVM，JDK 17 字节码，零 Android/AndroidX/Gson/Hilt/OkHttp 依赖；承载 `HttpResult`、`BaseResponse`、`HttpError`、`ErrorMapper`、`ErrorDisplayStrategy`、`CryptoProvider`、`ResponseErrorListener`、`KVStore`、`AsyncKeyValueStore`、`StorageNamespace`、`RetryPolicy` 与 `PagingUiState`。它是 KMM 与插件化的前置解耦层，`swallow` 通过 `api project(':foundation-contracts')` 重导出，存量 import 无需改动。
2. **`:swallow` / `dream-whale`**：新项目唯一必引的干净核心坐标。彻底剥离 `foundation-legacy-compat`、5 项老库（`eventbus`/`easypermissions`/`utilcodex`/`multidex`/`lifecycle-common-java8`）、`immersionbar`、`org.apache.http.legacy`、`legacy.support.v4`、5 项敏感 Manifest 权限（仅留 `INTERNET` + `ACCESS_NETWORK_STATE`）、14 个老基类/危险壳类与对应 ProGuard 规则；`BaseApplication` 改继承 `android.app.Application`；新增 `EdgeToEdgeExt.enableEdgeToEdgeCompat()` 替代 `ImmersionBar` 并修复 `PermissionRequester` 取消清理。以 `FoundationConfig` Builder 生成不可变配置快照，通过 `AppStartup`/Hilt contributor 提供声明式入口，包含 MVVM/UDF 双轨、MMKV 双写回滚、Room `exportSchema` 与 `TheRouterCompat` 门面。
3. **`:foundation-legacy-compat`**：独立兼容坐标，通过 `compileOnly project(':swallow')` 编译（发布 POM 0 命中 `dream-whale`），保包名承接 14 个老基类/壳类（`BaseActivity`/`BaseFragment`/`BaseLazyFragment`/`FastBaseActivity`/`BaseViewModel`/`NonStickyLiveData`/`BaseStateEvent`/`IActivity`/`IFragment`/`ViewBehavior`/`CustomProgressDialog`/`SSLSocketClient`/`storage.FoundationConfig`/`GlobalConfiguration`）、5 项老库 + `immersionbar`、5 项敏感 Manifest 权限与对应 ProGuard 规则。新项目**严禁**引入该坐标；仅老项目显式背负。
4. **`:foundation-bom`**：`java-platform` **只管理公网坐标**（gyps 自身三坐标 + 公网三方基础设施，POM 0 命中 `com.walle.mobile`），配合 `libs.versions.toml` 管理依赖真源。业务项目默认 `implementation(platform(...))`，发布基础库才使用 `api(platform(...))`。

### 10.2 核心实现特点

- **Additive 零割裂平升**：公共包名、旧构造器、旧门面和 `CryptoProvider` 两方法 ABI 保留；新能力走重载、新类型或兼容桥，避免下游大规模重构。
- **GoF 模式克制落地**：Builder 管理不可变配置，Strategy 解耦错误展示/加密/重试，Facade 收敛 Glide/路由/KV 入口，Template Method 固化 `safeApiFlow`；每个模式对应已验证缺陷，不做装饰性抽象。
- **R8 就绪**：`consumer-rules.pro` 覆盖配置入口、KSP/反射契约、网络/存储接口和 Room/Repository 兜底；库模块不自行 shrink 公共 API，由最终 App 统一 `minifyEnabled`/`shrinkResources`。
- **KMM/插件化前置**：纯契约层不依赖 Android，既可被 JVM 测试直接验证，也为后续 KMM 或插件边界提供稳定接口。
- **底座综合评分**：`3.x` 收官综合评分为 **8.6 / 10**，这是 `gyps 3.x` 在保持下游零割裂前提下的当前上限；评分已纳入 Wave 12 底座 P0/P1 修复、Wave 11 工具链与核心依赖对齐、Wave 10 Hilt 细节收敛与目标 4 模块 100% 纯 Kotlin 化、Wave 9 收官净化（BOM 0 私有坐标、`flysdk:base` 0 `foundation-legacy-compat` / `utilcodex`）、Wave 8 双坐标边界、Wave 7 能力契约、Hilt 初始化时序、网络下载安全、MMKV 多进程、R8 规则、`!!` 清零与下游 **339/339** 门禁结果。

### 10.3 业务项目接入原则

```kotlin
// 新项目（直连 dream-whale 或经由 flysdk:base:3.0.0-alpha12 均 100% 干净；严禁引入 foundation-legacy-compat）
dependencies {
    implementation(platform(libs.foundation.bom))
    implementation(libs.dream.whale)
    // 或企业新项目：implementation("com.walle.mobile:base:3.0.0-alpha12")
}

// 老业务项目（comp-android / smartfactory / LivestockFarmingHub 在各自 app/build.gradle 显式引入）
dependencies {
    implementation(platform(libs.foundation.bom))
    implementation(libs.dream.whale)
    implementation(libs.foundation.legacy.compat)
}
```

接入验收固定检查：`kapt=0`、routeMap `44/36`（适用于当前双壳基线）、ABI/Storage/Room Migration 契约、R8 release、M-1 Release 密钥门禁，以及无真实密钥/Token/密码入库；新项目必须验证 `dream-whale` 与 `com.walle.mobile:base` POM 均不含 `foundation-legacy-compat` 与老库，老项目必须验证双坐标显式声明。

## 11. Wave 12 配套文档索引

- [移动端 3.x 架构守卫规则文档](./GUARDRAIL_RULES_3X.md)：冻结双壳存量基线、CI/单测门禁、红线与“只减不增”迁移规则。
- [3.x → 4.x AI Agent 标准化开发参考手册](./AI_AGENT_3X_TO_4X_HANDBOOK.md)：提供声明式配置、UDF、Repository、权限、事件、存储和 TheRouter 的唯一推荐写法，以及 4.0 平滑演进自检清单。

Wave 11（`3.0.0-alpha11`）完成了工具链与核心依赖最新稳定版对齐（Kotlin 2.4.21 / KSP 2.3.16 / AndroidX / OkHttp 5.4.0 / Glide 5.0.7 / MMKV 2.5.0）并延续 Hilt 细节收敛与目标 4 模块 100% 纯 Kotlin 化；Wave 12（`3.0.0-alpha12`）在此基线上完成底座 P0/P1 修复与文档/契约收口（默认错误监听、日志默认安全、OkHttp 5 内部 API 清理、网络/日志健壮性与 Glide 归属边界），三仓已发布并合计 **339/339** 全绿；不仅直连 `dream-whale` 的新项目干净，经由 `flysdk:base:3.0.0-alpha12` 创建的新企业项目也 100% 彻底干净（fastjson 已彻底移除）；`foundation-legacy-compat` 仅由老业务项目显式引入，`foundation-bom` 只管理公网坐标；后续 `4.0` 再拆分模块、去除 `ManifestParser` 反射并切换 `kotlinx.serialization`。
