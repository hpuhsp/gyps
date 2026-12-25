# foundation-contracts（`io.github.hpuhsp:foundation-contracts`）

发布物：`io.github.hpuhsp:foundation-contracts:3.0.0-alpha12`（坐标取自 `gradle.properties` 的 `GROUP` / `VERSION_NAME`）。

## 职责
- 纯 Kotlin/JVM 契约层（`java-library`，JDK 17 字节码），零 Android / AndroidX / Gson / Hilt / OkHttp 依赖
- 承载 `HttpResult`、`BaseResponse`、`HttpError`、`ErrorMapper`、`ErrorDisplayStrategy`、`CryptoProvider`、`NoOpCryptoProvider`、`ResponseErrorListener`、`KVStore`、`AsyncKeyValueStore`、`StorageNamespace`、`RetryPolicy`、`PagingUiState`
- 作为 KMM 与插件化的前置解耦层；`:swallow` 通过 `api project(':foundation-contracts')` 重导出，下游原 `import` 无需改动

## 依赖方向
`swallow → foundation-contracts`；本模块不依赖任何 Android 或上层模块
- 唯一运行期依赖：`org.jetbrains.kotlinx:kotlinx-coroutines-core`（KMP 兼容）
- 测试依赖：`junit`、`kotlinx-coroutines-test`

## 验证
```bash
./gradlew :foundation-contracts:test
./gradlew :foundation-contracts:publishToMavenLocal     # 只到本地 ~/.m2；远端发布须走发布审批流程
```

## 禁止
- 禁止引入 Android/AndroidX/Gson/Hilt/OkHttp 等平台或重型依赖，保持纯 JVM/KMM 可编译
- 禁止 `kapt`（本模块为纯 Kotlin/JVM）
- 禁止把真实密钥、Token、内网地址写入源码或 POM；开发配置项只保留名字
- 禁止未经审批直接发布远端仓库；本地联调仅使用 `publishToMavenLocal`
