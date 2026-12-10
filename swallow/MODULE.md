# swallow（`com.swallow.fly`）

发布物：`io.github.hpuhsp:dream-whale:2.0.0-rc.1`（坐标取自 `gradle.properties` 的 `GROUP` / `POM_ARTIFACT_ID` / `VERSION_NAME`）。

## 职责
- 网络栈（Retrofit + OkHttp + UrlManager）、Glide 基建、权限、ImmersionBar、Timber、EasyPermissions
- 对外 `api` 暴露 `cn.therouter:router`（Phase 2 起替代 ARouter）

## 依赖方向
`base → swallow`；swallow 不依赖任何上层模块

## 验证
```bash
./gradlew :swallow:assembleDebug
./gradlew :swallow:testDebugUnitTest
./gradlew :swallow:publishToMavenLocal     # 只到本地 ~/.m2，禁止发远端
```

## 禁止
- 禁止 `kapt`（Hilt / Room / Glide / TheRouter 全 KSP）
- 禁止 `publish` 到远端仓库；本地联调只允许 `publishToMavenLocal`
- 发布相关的 `Sign` 任务在 `publishToMavenLocal` 时自动禁用，**不要**去读取签名文件

## Phase 3 增量（`feat/sop-phase3-foundation`）

### KV 存储（Strategy + Adapter）
- 工厂：`KVStoreFactory.sharedPreferences(context, spName)` / `kvStore(...)` / `asyncStore(...)`
- 后端：`FoundationConfig.kvBackend = MMKV_DUAL_WRITE`（默认，MMKV 主写 + 旧 SP 镜像双写）或 `LEGACY_SP_ONLY`（回滚）
- 命名空间统一登记在 `StorageNamespace`（`SH_omp` / `default_sp` / `equipment_sp` / `comprehensive_sp` / `config`）；`dev_id.xml` 保持独立
- 适配器：`MmkvSharedPreferencesAdapter`（首次导入 + 双写 + `getAll()` 安全 + `__mmkv_migrated_v1__` 幂等标记）
- **对外签名不变**：`LocalShareResource(@Inject constructor(prefs: SharedPreferences))`、`getLong(key)=Long.MAX_VALUE`

### Room 安全化
- `AppDataBase` 维持 `version = 1`，`exportSchema = true`，schema 在 `swallow/schemas/com.swallow.fly.db.AppDataBase/1.json`
- 已移除 `allowMainThreadQueries()` 与 `fallbackToDestructiveMigration()`
- 新增 `suspend` API（`saveSuspend` / `getSuspend` / `deleteSuspend`），原同步 `save` / `get` / `delete` 完整保留

### 发布
- `./gradlew :swallow:publishAllPublicationsToLocalStagingRepository` → `build/staging-repo`
- 远端仓仅在设置 `FOUNDATION_MAVEN_URL` 时注册（凭据只从本地 `~/.gradle` 或环境变量读）
