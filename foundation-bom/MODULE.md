# foundation-bom（`io.github.hpuhsp:foundation-bom`）

发布物：`io.github.hpuhsp:foundation-bom:3.0.0-alpha10`（`java-platform`，坐标取自 `gradle.properties` 的 `GROUP` / `VERSION_NAME`）。

## 职责
- 公网版本约束唯一入口：只装 `constraints`，不含任何代码、资源或包名，不影响 `com.swallow.fly` 的 namespace 与 R 归属
- 当前 **20 条公网 constraints**：gyps 自身三坐标（`dream-whale`、`foundation-contracts`、`foundation-legacy-compat`）+ 公网三方基础设施（`androidx.startup`、OkHttp、Retrofit、Room、MMKV、Hilt、Glide、TheRouter、EventBus）
- 已彻底移除公司内网私有坐标 `com.walle.mobile:base`；`com.walle.mobile:base` 由 `flysdk` 独立发布、由业务项目在 `libs.versions.toml` 中自行声明版本

## 依赖方向
纯平台模块，无上游源码依赖；下游业务/库通过 `implementation(platform("io.github.hpuhsp:foundation-bom:<version>"))` 或基础库 `api(platform(...))` 引入版本约束
- 不包含任何 `dependencies` 实现，仅使用 `javaPlatform { allowDependencies() }` + `constraints`
- 约束 `foundation-legacy-compat` 版本但不强制引入，老项目按需显式声明

## 验证
```bash
./gradlew :foundation-bom:generatePomFileForBomPublication
./gradlew :foundation-bom:publishToMavenLocal     # 只到本地 ~/.m2；远端发布须走发布审批流程
```
生成 POM 位于 `foundation-bom/build/publications/bom/pom-default.xml`；契约测试会校验 POM 0 命中 `com.walle.mobile` 且三坐标/公网约束版本正确。

## 禁止
- 禁止重新加入 `com.walle.mobile:base` 或任何公司内网私有/不可公开解析的坐标
- 禁止把平台模块当实现库使用（不添加业务代码、资源、Android 插件或依赖实现）
- 禁止 `kapt`
- 禁止未经审批直接发布远端仓库；本地联调仅使用 `publishToMavenLocal`
