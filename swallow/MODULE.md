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
