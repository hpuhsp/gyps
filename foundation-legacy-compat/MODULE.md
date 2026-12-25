# foundation-legacy-compat（`com.swallow.fly.legacy.compat`）

发布物：`io.github.hpuhsp:foundation-legacy-compat:3.0.0-alpha12`（坐标取自 `gradle.properties` 的 `GROUP` / `VERSION_NAME`）。

## 职责
- **显式兼容桥坐标**：仅保留 5 项老库 + `immersionbar` + 14 个老基类，保证老项目显式同时依赖 `dream-whale` 与 `foundation-legacy-compat` 时零源码改动
- 5 项老库（`api`）：`eventbus`、`easypermissions`、`utilcodex`、`androidx.multidex`、`lifecycle-common-java8`，另 `immersionbar`
- 14 个老基类/壳类（100% 保留原包名/原路径）：`BaseActivity`、`BaseFragment`、`BaseLazyFragment`、`FastBaseActivity`、`BaseViewModel`、`NonStickyLiveData`、`BaseStateEvent`、`IActivity`、`IFragment`、`ViewBehavior`、`CustomProgressDialog`、`SSLSocketClient`、`storage.FoundationConfig`、`GlobalConfiguration`
- 承接 5 项旧 Manifest 权限（`WRITE/READ_EXTERNAL_STORAGE`、`ACCESS/CHANGE_WIFI_STATE`、`READ_PHONE_STATE`）与对应旧 ProGuard 规则
- loading 专属资源随 `CustomProgressDialog` 归属本模块；`SSLSocketClient` 已转为纯 Kotlin（`object` + `@JvmStatic` + `@Deprecated` + MITM 安全警告）

## 依赖方向
`老业务项目 → foundation-legacy-compat（显式） + dream-whale（显式）`；本模块 `compileOnly project(':swallow')`，发布 POM 不绑定 `dream-whale`
- `compileOnly`：`:swallow`、`androidx.annotation`
- `testImplementation`：`:swallow`、`junit`、`org.json`、`androidx.arch.core:core-testing`、`kotlinx-coroutines-test`

## 验证
```bash
./gradlew :foundation-legacy-compat:testDebugUnitTest
./gradlew :foundation-legacy-compat:assembleRelease
./gradlew :foundation-legacy-compat:publishToMavenLocal   # 只到本地 ~/.m2；远端发布须走发布审批流程
```

## 禁止
- 禁止新项目引入本坐标（新项目只引 `foundation-bom` + `dream-whale`，或企业门面 `com.walle.mobile:base`）
- 禁止把 `dream-whale` / `swallow` 配成 `api`/`implementation` 进入发布 POM（避免反向绑死核心底座；仅允许 `compileOnly`）
- 禁止 `kapt`（KSP-only）
- 禁止新增老库/老基类债务；本模块仅减不增，随 4.0 兼容期结束整体退场
- 禁止未经审批直接发布远端仓库；本地联调仅使用 `publishToMavenLocal`
