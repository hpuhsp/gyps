# 迁移指南：gyps 1.x → dream-whale 2.x（含 flysdk / 业务 App 接入）

> 运行单：`gyps-flysdk-upgrade`（LoopForge SOP / Milestone A 产出）
> 适用对象：直接依赖 `com.github.hpuhsp:gyps` 的基础库（如 flysdk）与业务 App。
> 红线：全文不含任何签名/发布凭据，也不含内网地址。

## 0. 一句话结论

**包名不变、坐标变**。接入方基本只需换一行依赖 + 升构建工具链；业务代码层面的改动集中在 Hilt 注解与 Kotlin 语法糖（后者只在 2.x 系列的新代码里出现）。

## 1. 替换依赖坐标

```kotlin
dependencies {
    // 旧
    // implementation("com.github.hpuhsp:gyps:1.4.5")
    // 新（本地联调阶段先走 mavenLocal）
    implementation("io.github.hpuhsp:dream-whale:2.0.0-rc.1")
}
```

仓库配置（本地联调阶段）：

```kotlin
repositories {
    mavenLocal()      // 2.0.0-rc.1 只在本地 ~/.m2
    google()
    mavenCentral()
}
```

> 正式发布渠道（远端 Maven）本阶段**禁止**开启；等发布策略确定后再改。

## 2. 构建工具链：把版本钉死在同一张表上

| 组件 | 目标版本 | 备注 |
|---|---|---|
| AGP | 9.5.3 | AGP 9.x 需要 Gradle 9.x |
| Gradle | **9.6.0** | ⚠ 见下方「已知坑」 |
| Kotlin | 2.3.21 | AGP 9 使用内置 Kotlin 支持 |
| KSP | 2.3.15 | 与 Kotlin 编译器版本解耦的 KSP2 版本线 |
| Hilt | **2.61** | ⚠ 实测必需：2.60.1 内置的 `kotlin-metadata-jvm` 只认 metadata ≤2.2.0，Kotlin 2.3.21 产出 2.3.0，kapt 直接失败；2.61 起支持 |
| Room | 2.8.5 | 仍用 Android JVM 线，不迁 room3 |
| Glide | 5.0.5 | |
| Retrofit / OkHttp | 3.0.0 / 5.1.0 | 见 §8 |
| compileSdk / targetSdk | 36 | |
| minSdk | 24 | |
| JDK 运行 / 字节码 | 21 / 17 | |

### 已知坑（实测，2026-12-07）

- **AGP 8.12.3 + Gradle 9.6.0 直接不兼容**：Gradle 9.6.0 删除了内部 API `org.gradle.api.problems.internal.InternalProblems`，AGP 8.x 仍依赖它，配置阶段就会抛
  `Failed to create service 'com.android.build.gradle.internal.errors.AndroidProblemReporterProvider'`。
  官方提示原文：*"Update the plugin to a version that no longer uses Gradle internal APIs, or use Gradle 9.5."*
  → 结论：**AGP 与 Gradle 必须成对升级**，不能只升 Gradle。
- 本机 SDK 只装了 `android-36.1`（`ApiLevel=36.1`），没有 `android-36` 平台目录；AGP 9.5.3 在 `compileSdk 36` 时会**自动下载并安装** `platforms;android-36`（本次实测成功，无需手工 sdkmanager）。
- **AGP 9 内置 Kotlin 与 kapt 互斥**：应用 `kotlin-kapt` 会报
  *"The 'org.jetbrains.kotlin.kapt' plugin is not compatible with built-in Kotlin. Use 'android.builtInKotlin=false' and 'android.newDsl=false' to temporarily bypass."*
  本项目 ARouter 依赖 kapt（无 KSP 版本），因此在 `gradle.properties` 里关闭内置 Kotlin、显式应用 `org.jetbrains.kotlin.android:2.3.21`，kapt 工作正常（实测 `:swallow:kaptDebugKotlin` 通过）。
- **Hilt 必须 ≥2.61**：2.60.1 的 kapt 处理器只支持 Kotlin metadata ≤2.2.0，遇到 Kotlin 2.3.21 的 2.3.0 metadata 直接抛
  `IllegalArgumentException: Provided Metadata instance has version 2.3.0, while maximum supported version is 2.2.0`。

## 3. 注解处理器：KSP 与 kapt 分工

| 组件 | 处理器 | 说明 |
|---|---|---|
| Room 2.8.5 | **KSP** | `ksp("androidx.room:room-compiler:2.8.5")` |
| Hilt 2.60.1 | **KSP** | `ksp("com.google.dagger:hilt-compiler:2.60.1")` |
| ARouter 1.5.2 | **kapt**（保留） | 无 KSP 版本，禁止擅自更换路由框架 |
| Glide 5.0.5 | KSP 优先，回落 `annotationProcessor` | 以 Script Gate 实证为准 |

KAPT 与 AGP 9 的内置 Kotlin 组合需要在真实构建中验证；若失败，先保留 `kapt` 的显式插件应用，不要用 `@Suppress` 掩盖。

## 4. AndroidX / Jetifier

2.x 已全量 AndroidX：接入方在**确认自身依赖树没有 support 库**后，应关闭

```properties
android.enableJetifier=false
```

关闭前用 `./gradlew dependencies` 自查是否仍有 `com.android.support:*` 残留。

## 5. minSdk 24

2.x 基线为 24。低于 24 的接入方有两种选择：
1. 跟随升级到 24（推荐）；
2. 暂留旧版 gyps 1.4.5，等业务改造完成后再迁。

## 6. JDK / JVM 目标

- 构建用 **JDK 21**（Android Studio 自带 JBR 21 即可）；
- `compileOptions` 与 Kotlin 字节码目标统一 **17**：

```kotlin
android {
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin { jvmToolchain(17) }
```

## 7. 凭据管理（**必读**）

历史仓库曾把签名信息放在 `signing.properties` / `gradle.properties` 中并入库，这是**必须停止**的做法：

1. 签名文件与口令一律不入库：改用环境变量或本机未跟踪的配置文件（`*/signing.properties` 已在 `.gitignore` 中忽略）；
2. CI 侧使用受保护的 CI/CD 变量（Masked + Protected），不在 `.gitlab-ci.yml` 明文中出现；
3. 若历史提交里已有真实密钥，应做密钥轮换 + `git rm --cached` 并重写历史（由仓库 owner 决策）；
4. 迁移期任何 diff、日志、报告都不得出现凭据明文；`script_gate.py` 已内置 `secret_diff_blacklist` 拦截。

## 8. 网络栈：Retrofit 2 → 3、OkHttp 4 → 5

| 项 | 2/4.x 写法 | 3/5.x 写法 | 备注 |
|---|---|---|---|
| 依赖 | `com.squareup.retrofit2:retrofit:2.x` | 同 group，版本 3.0.0 | 包名保持 `retrofit2.*`，多数调用无需改 |
| Converter | `converter-gson` | 同坐标 3.0.0 | |
| OkHttp | `com.squareup.okhttp3:okhttp:4.x` | 5.1.0 | 5.x 默认公开 `Call.Factory` 构建方式不变 |
| 拦截器 | `addInterceptor` | 不变 | |
| 动态域名 | `me.jessyan:retrofit-url-manager` | 需验证与 OkHttp 5 的兼容性 | 若冲突，改为自研 `Interceptor` 替换 |

## 9. 常见错误与处置

| 报错 | 原因 | 处置 |
|---|---|---|
| `Failed to create service '...AndroidProblemReporterProvider'` | AGP 8.x 搭配 Gradle 9.6 | AGP 与 Gradle 成对升级（AGP 9.x + Gradle 9.x） |
| `Could not resolve io.github.hpuhsp:dream-whale:2.0.0-rc.1` | 未执行本地发布 | 先在 gyps 仓库 `publishToMavenLocal` |
| `Class 'X' was compiled with an incompatible version of Kotlin` | Kotlin/KSP/Hilt 版本不匹配 | 按 §2 表格统一 |
| `Unresolved reference: kotlinx.android.synthetic` | Kotlin 2.x 已移除 Android Extensions | 迁移到 ViewBinding |

## 10. 回滚

1. 依赖回退：把坐标改回 `com.github.hpuhsp:gyps:1.4.5`，构建工具链回退到 AGP 8.x + Gradle 8.x；
2. 本地产物清理：删除 `~/.m2/repository/io/github/hpuhsp/dream-whale/`；
3. 源码回滚：所有升级都在隔离分支进行，`git reset --hard <基线>` 即可。
