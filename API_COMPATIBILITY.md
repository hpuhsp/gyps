# API 兼容性对照：`com.github.hpuhsp:gyps:1.4.5` → `io.github.hpuhsp:dream-whale:2.0.0-rc.1`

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
