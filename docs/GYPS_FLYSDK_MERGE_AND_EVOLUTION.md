# gyps 与 flysdk 合并必要性评估 + 最佳实践技术演进路线（Phase 3 ~ Phase 6）

- 作者：Eva（永恒号「工程与架构」席位；Phase 1~3 三仓改造与门禁执行者）
- 日期：2026-12-10（Wave 12 终态更新：2026-12-25）
- 性质：**只读架构决策文档**（未修改任何代码仓库）
- 实证来源：
  - `sop-runs/phase3-foundation-modernization/engineering-feasibility-stage1.md`（下游引用面全仓扫描）
  - `sop-runs/phase3-foundation-modernization/architecture-audit.md`（结构性隐患审计）
  - `spec-precheck-moon.json`（Moon 预检红线）
  - `review-report-r1.json` / `review-report-r2.json`（跨引擎复审：R1 CHANGES_REQUESTED → R2 PASS）
  - `phase35-mvvm-modernization/wave7-gyps-alpha07.md` 与 `wave7-downstream-alpha07.md`（Wave 7 alpha07 能力、下游门禁与发布实证）
  - `phase35-mvvm-modernization/wave8-gyps-alpha08.md` 与 `wave8-downstream-alpha08.md`（Wave 8 双独立坐标剥离、下游门禁与发布实证）
  - `phase35-mvvm-modernization/wave9-gyps-alpha09.md` 与 `wave9-downstream-alpha09.md`（Wave 9 `3.0.0-alpha09` 收官净化：BOM 去私有坐标、`flysdk:base` 脱钩 legacy-compat/utilcodex、下游升级与残留清理实证）
  - `phase35-mvvm-modernization/wave10-gyps-alpha10.md` 与 `wave10-downstream-alpha10.md`（Wave 10 `3.0.0-alpha10`：Hilt 细节收敛 + 目标 4 模块 100% 纯 Kotlin 化、下游升级与残留清理实证）
  - `phase35-mvvm-modernization/wave11-gyps-alpha11.md` 与 `wave11-downstream-alpha11.md`（Wave 11 `3.0.0-alpha11`：工具链与核心依赖最新稳定版对齐、`flysdk` 移除 0 引用 `fastjson:1.2.48`、三仓发版与下游验证实证）
  - `phase35-mvvm-modernization/wave12-gyps-alpha12.md` 与 `wave12-downstream-alpha12.md`（Wave 12 `3.0.0-alpha12`：底座 P0/P1 修复、三仓发版与下游同步实证）
  - 三仓门禁：`verify-milestone-a.json` / `verify-milestone-b.json` / `verify-milestone-c.json`（exit 0）
  - 本轮为核数做的只读复扫：`@Route(` 出现次数、`:msc` 源码数、`com.hsp.resource` 下游引用面

---

## 0. 结论先行（TL;DR）

| 问题 | 结论 |
|---|---|
| 现在该不该把 `gyps` 和 `flysdk` 物理合并成一个仓库/一个 AAR？ | **不该。** 三仓 11,002 次 `com.swallow.fly.*` + 3,554 次 `com.chivalrous.sdk.*` 引用，改包名等于把 `comp-android` / `smartfactory` / `LivestockFarmingHub` 全部重写；硬合并的收益（少一个仓）远小于成本（数月重构 + 全量回归 + 真机复测） |
| Phase 3 已落地的方案（双仓双核 + `foundation-bom`）站得住吗？ | **站得住，它就是未来 6~12 个月的正确答案。** 它把成本花在「版本对齐」这件一次性事务上，把风险留在「包名与坐标」之外 |
| 中期最该做的一次架构动作是什么？ | **不是合并 AAR，而是「源码归口」**：在 `gyps` 的 GitHub 公网依赖成为供应链风险、或跨仓联调漏刷 `mavenLocal` 已经成为事故来源时，把 `gyps:swallow` 以 **`:foundation-infra` 源码模块**身份收进企业 GitLab Monorepo，**产物仍分模块发布、包名仍是 `com.swallow.fly.*`**，下游 0 改动 |
| 触发「必须收归私有」的四个硬条件 | ① GitHub 不可达/被限流影响构建；② 一次发布需要跨两仓手工协调超过 2 次/月；③ 联调出现「本地通过、CI 红」的版本漂移事故 ≥2 次/季度；④ `gyps` 维护人力 < 1 人且无备份 |

---

## 1. 现状解剖：两个底座到底是什么

> **Phase 3 历史快照**：本节及 §2–§5 保留 Phase 3 初期现状与路线分析（当时 BOM 为 18 条约束且仍包含 `com.walle.mobile:base`）；当前 `3.0.0-alpha12` 终态事实、BOM 20 条公网约束与三仓状态以 §9 为准。

### 1.1 仓库与发布坐标

| 维度 | `gyps` | `flysdk` |
|---|---|---|
| 源码托管 | **个人 GitHub** `hpuhsp/gyps`（本机 `gh` 未认证，Phase 3 只交付 `format-patch`） | **企业 GitLab（内网）** `mobile-dev/sh-mob-flysdk`（project_id=30） |
| 发布物 | `io.github.hpuhsp:dream-whale:3.0.0-alpha12`（由 `:swallow` 打包，Central `PUBLISHED`，deployment `884703cc-7039-4b03-bdb3-31965270b162`；`develop@df16495e8e58807173a3bd5e054c02e74d50e2d2`，Tag `3.0.0-alpha12` 对象 `f2cc3482`） | `com.walle.mobile:base:3.0.0-alpha12`（由 `:base` 打包，GitLab Package Registry project 30 package `55`，Tag `canary/3.0.0-alpha12` 对象 `b7b1d11a`；MR `!14` 已 squash 合入 `develop@1c5d37047968e04549c7d20a91c02ad445923e08`） |
| 包名 | `com.swallow.fly.*`（核心）、`com.hsp.resource.*`（UI 小件）、`com.hsp.msc`（空） | `com.chivalrous.sdk.*` |
| 模块构成 | `:swallow` 93 文件 / 8,142 LOC；`:base` 15 文件 / 3,301 LOC；`:msc` **0 生产源码**（只有 assets/jniLibs，`src` 下仅两个测试桩） | `:base` 62 文件 / 9,309 LOC；`:app` 示例宿主，非发布物 |
| 职责 | MVVM 基座（`BaseActivity`/`BaseViewModel`/`BaseRepository`/`PageListState`）、网络栈（Retrofit+OkHttp+UrlManager）、统一响应（`HttpResult`/`BaseResponse`）、Room 缓存、SP、MMKV 初始化、Glide、图片选择、多状态布局 | 设备/企业域：`AppLocalResource`（网络配置/设备号/企业号）、`AppUtils`、`initCustomActionBar` 等 UI 扩展、`widget/*`（13 个）、`network/*`、`app/*`（`BaseAppLifecycleImpl`、DI 模块） |
| 当前依赖方向 | 无下游依赖（最底层）；`foundation-legacy-compat` 以 `compileOnly project(':swallow')` 独立存在；`foundation-bom` 只管理公网坐标（0 命中 `com.walle.mobile`） | 仅 `api(libs.dream.whale)` + `api(platform(libs.foundation.bom))`（Wave 9 已彻底移除 `api(libs.foundation.legacy.compat)` 与 `:base` 内 5 处 `utilcodex` 调用，POM 0 命中 `foundation-legacy-compat`） |

### 1.2 下游引用面（这是「能不能合并」的唯一硬约束）

全仓正则扫描（`.kt`/`.java`，排除 `build/`）：

| 仓库 | 源码文件 | `com.swallow.fly.*` | `com.chivalrous.sdk.*` | `com.hsp.resource.*` | ARouter |
|---|---|---|---|---|---|
| comp-android（1414 文件） | 1414 | **535 文件 / 2,131 次** | 119 / 121 | 2 / 2 | 0（Phase 2 迁完） |
| smartfactory（5166 文件） | 5166 | **1,997 / 4,929** | **1,653 / 2,894** | 0 | **289 / 341** |
| LivestockFarmingHub（3757 文件） | 3757 | **1,540 / 3,942** | 426 / 539 | 0 | **252 / 304** |
| **合计** | 10,337 | **11,002 次** | **3,554 次** | 2 次 | 541 文件 |

高频符号（决定兼容红线）：

- `com.swallow.fly.R.string.request_data` **628 次**（跨模块资源引用；`nonTransitiveRClass=true` 后已全部显式限定）
- `BaseViewModel` 615（smartfactory）、`doSuccess` 611、**`com.chivalrous.sdk.cache.AppLocalResource` 607**、`PageListState` 618（LivestockFarmingHub）
- comp-android 侧：`BaseViewModel` 173、`BaseResponse` 170、`doSuccess` 156、`BaseActivity` 147

### 1.3 硬合并的三条不可逾越的破坏点

| 破坏点 | 事实 | 后果 |
|---|---|---|
| 包名重命名 `com.swallow.fly` | 11,002 次引用（含 import、限定引用、KSP 生成代码绝对类名） | 需改 7,000+ 行，等价整仓重写；Hilt/Room/TheRouter 的 KSP 产物字节码引用全部失效 |
| 包名重命名 `com.chivalrous.sdk` | 3,554 次；`AppLocalResource` 单类 607 次 | 同上 |
| 资源归属变更（`R`） | `com.swallow.fly.R.string.request_data` 单符号 628 次；comp-android 在 Phase 2 已为 `nonTransitiveRClass` 重写 **674 处** R 限定 | 改包名 = 628 处 R 引用再次全量失效，Phase 2 的 674 处工作作废 |

> **判定：物理合并 + 改包名 = 禁止项**（与 `spec-precheck-moon.json` 的 F-2 红线一致：包名与 R 归属不动）。

### 1.4 现状的四个真实痛点（这些才是「合并」想解决的问题）

| 痛点 | 症状 | 现有证据 |
|---|---|---|
| **P1 依赖重复** | `gyps:base` 与 `flysdk:base` 同时 `api` 声明 `pictureselector` / `brvah` / `flexibledivider` / `flycotablayout` / `material-dialogs:bottomsheets`；`flysdk:base` 还 `api(libs.dream.whale)` 后再显式 api 一次 okhttp/retrofit/eventbus | Phase 3 已按 Moon F-1 保留 4 条 UI `api`（因 `dream-whale.pom` 不含），仅删掉与 `dream-whale.pom` 重复的 `eventbus`（`base` 的 pom 中 `eventbus` 出现 0 次） |
| **P2 隐式透传** | `flysdk:base` 的 `api(dream-whale)` 让下游同时看见两套命名空间，业务可绕过 flysdk facade 直接用 gyps 类型 | `architecture-audit.md` §3.1 |
| **P3 发布原子性缺失** | 跨两仓、跨两次 CI 才能发一套「BOM + base」；任一步漏刷 `~/.m2` 就出现「本机绿、CI 红」 | Phase 3 门禁里必须显式加 `--refresh-dependencies` 才能确保吃到 gyps 新产物 |
| **P4 供应链与人力** | `gyps` 在**个人 GitHub**，`gh` 未认证导致 Phase 3 只能交 `format-patch`；维护人力单点 | Stage 5 交付事实：`gyps-phase3.patch` 168,276 字节 / 7 commit，未推 GitHub |

**关键判断：P1~P4 全部可以「不合并包名」解决。** 合并只是解决 P3/P4 的一种手段，而且是最贵的那种。

---

## 2. 四种模式横向对比（打分 + 风险 + 成本）

评分口径：**5 = 最优，1 = 最差**。权重：下游零破坏 30%、发布可治理 20%、长期可维护 20%、迁移成本 15%、供应链安全 15%。

| 维度 | A 完全分治（现状放任） | B 硬合并（一仓一 AAR，改包名） | C 双仓双核 + BOM（**Phase 3 已落地**） | D Monorepo 源码归口 + 多 Artifact（中长期候选） |
|---|---|---|---|---|
| 下游零破坏 | 5（什么都不动） | **1**（11,002 + 3,554 次引用全改） | 5（坐标/包名/R 全不动） | 5（源码归口，产物坐标与包名不变） |
| 发布可治理 | **2**（两仓各自发，无版本对齐） | 4（一次构建一次发，但影响面巨大） | 4（BOM 对齐 20 条约束，仍需两仓各发一次） | **5**（一次 CI 出多 Artifact，原子发布） |
| 长期可维护 | **2**（双底座各自漂移） | 3（合成一坨，边界消失，变更影响面扩大） | 4（边界清晰：infra / enterprise / ui） | **5**（源码一处，模块边界即发布边界） |
| 迁移成本 | 5（0） | **1**（数月 + 全量回归 + 真机复测） | 4（Phase 3 已完成，成本已付） | 3（一次性搬仓 + CI 重建，但下游 0 改动） |
| 供应链安全 | **1**（个人 GitHub 公网单点） | 3（进企业库，但承担大重构风险） | 3（BOM 在内网，dream-whale 仍来自 GitHub） | **5**（全部在企业 GitLab / 内网 Nexus） |
| **加权总分** | **3.20** | **2.30** | **4.15** | **4.70** |
| 风险等级 | 中（慢性风险：漂移、单点） | **极高**（Blocker 级，等价返工） | 低（已实证） | 中（一次性工程，需窗口期） |
| 典型失败模式 | 半年后两仓版本再次错位，`base` 与 `dream-whale` 不兼容 | 改到一半发现 KSP 产物/AAR 字节码不兼容，回滚成本极高 | BOM 与直连依赖混用，绕过版本对齐 | 搬仓期间 CI 双轨，发布错版 |

### 2.1 为什么 B（硬合并）明确排除

- **收益**：少一个仓库、少一次发布。**成本**：7,000+ 行包名改造 + 628 处 R 引用 + KSP 产物重生成 + 三仓全量回归 + `smartfactory`（5,166 文件）/`LivestockFarmingHub`（3,757 文件）真机复测。
- 合并后 `ApiConfig`/`BuildConfig` 跨层耦合、UI 资源与业务约束混在一个 ABI 里，**每次小改动都会扩大发布影响面**（`architecture-audit.md` §1 已给出这一结论）。
- 结论：**成本/收益比 < 0.1，不进入讨论范围。**

### 2.2 为什么 C（当前基线）是短期唯一正确答案

- 它把「统一」放在**版本层**（`foundation-bom` 20 条 constraints（已移除 `com.walle.mobile:base` 私有坐标）：`dream-whale`、okhttp 5.4.0、retrofit 3.0.0、room 2.8.5、hilt 2.61、glide 5.0.7、therouter 1.4.0-rc1、mmkv-static 2.5.0、eventbus 3.3.1 等），不动包名、不动坐标、不动 R。
- 它把「分治」放在**实现层**：`core-infra`（`com.swallow.fly.*`）/ `enterprise-domain`（`com.chivalrous.sdk.*`）/ `ui-kit`（`com.hsp.resource.*`）各自独立发布、独立版本。
- 实证：Phase 3 三仓门禁 exit 0、**129 个离线单测全绿**（gyps 16 / flysdk 13 / comp 100）；Phase 3.5 为 **184 个离线单测全绿**（gyps 50 / flysdk 24 / comp 110）；alpha03 最终验证为 gyps 78、flysdk 37、comp 138，合计 **253/253**，`comp-android` 路由表 `app` 44 条 / `app-material` 36 条无串扰、`kapt=0`、`MaterialOfflineDatabase` 的 v1→v2 迁移由真实 SQLite（`sqlite-jdbc`）行为测试锁死。
- **C 的边界也要说清**：它没有解决 P3（发布原子性）与 P4（供应链），只是把这两件事的爆炸半径压到最小。

### 2.3 D（Monorepo 源码归口）什么时候才值得做——四个触发条件

D 的本质是：**源码一处管理，产物仍分模块发布，包名与 Maven 坐标保持兼容（必要时双坐标 + Maven 重定向）**。它不是「合并 AAR」，所以不触碰 11,002 次引用。

| 维度 | 触发条件（满足 ≥2 条即应启动评估） | 为什么这是硬指标 |
|---|---|---|
| **供应链安全 / GitHub 公网断联** | ① 构建或发布因 GitHub 不可达/限流失败 ≥1 次/月；② 公司合规要求「生产依赖不得来自个人账号」；③ GitHub 仓库出现无人响应的权限/2FA 风险 | Phase 3 的 `gyps` 交付已经被迫走 `format-patch`（`gh` 未认证），这已经是现实的断联样本 |
| **CI/CD 一次构建发布原子性** | ① 一次「BOM + base」发布需要人工协调 ≥2 次/月；② 出现「`mavenLocal` 漏刷导致本机绿、CI 红」≥2 次/季度；③ 需要一个 tag 同时对应 `dream-whale` + `base` + `foundation-bom` 三个产物 | 当前 BOM 已把「版本」统一，但「发布动作」仍分两仓两次；Phase 3 门禁必须加 `--refresh-dependencies` 正是这个痛点的实证 |
| **跨仓联调断层** | ① 一次跨层改动（如 KV 适配器签名调整）需要开两个 MR + 两次发布；② 联调环境长期跑 `includeBuild` 或 `mavenLocal` 快照 | Phase 3 的 `equipment_sp` 双写改造必须在 gyps（Adapter）与 flysdk（接入）两侧同时验证，就是典型的跨仓断层 |
| **个人维护 vs 团队协同** | ① `gyps` 有效维护人 < 1 人且无备份；② 出现「只有一个人能发版」的状态；③ 团队要求 Code Review / 分支保护 / 审计留痕 | 个人 GitHub + 个人 tokens 的组合无法满足企业审计 |

**结论：**
- 四个维度**当前只满足 1~1.5 条**（供应链：`gh` 未认证；联调：需两仓两次）。所以**现在做 D 偏早**。
- 建议节奏：**Phase 3 收口 → Phase 4 代表项目接入 → 企业内网 Nexus 全上线 + `smartfactory`/`LivestockFarmingHub` 完成接入后**，再启动 D 的评估（预期在 Phase 5 前后）。
- D 的执行形态（推荐）：
  ```
  企业 GitLab Monorepo（新建或并入 sh-mob-flysdk）
    :foundation-contracts      // 纯接口/契约：KVStore、路由门面、HttpResult、ABI 规约
    :foundation-infra          // = 今天的 gyps:swallow，包名仍 com.swallow.fly.*
    :foundation-ui-kit         // = 今天的 gyps:base（可选依赖），包名 com.hsp.resource.*
    :foundation-enterprise     // = 今天的 flysdk:base，包名 com.chivalrous.sdk.*（保持原样）
    :foundation-bom            // java-platform，20 条公网约束（已移除 com.walle.mobile:base）
  ```
  发布：`com.swallow.fly` 的 AAR 仍以 `io.github.hpuhsp:dream-whale` 坐标发布（含 groupId 重定向/双坐标兼容期），`com.walle.mobile:base` 坐标不变。**下游 pom 一行不改**。

---

## 3. 明确建议（按时间轴）

### 3.1 短期（Phase 3 收口 ~ Phase 4 期间）：**严禁改包名硬合并**

1. 先用 `foundation-bom` + 内网 Nexus 私服把「版本」这件事稳定输出：
   - `foundation-bom:3.0.0-alpha03`（当时 18 条 constraints；现已演进为 20 条公网约束）与 `dream-whale:3.0.0-alpha03` 已在 Maven Central `PUBLISHED`；
   - `com.walle.mobile:base:3.0.0-alpha03` 已进入 GitLab Package Registry；三仓 alpha03 版本消费与 develop 合入状态以最终验证台账为准；
   - 发布凭据只从 `FOUNDATION_MAVEN_URL/USER/PASSWORD` 注入（**零凭据入库**，`secret_diff_blacklist` 三仓为 0）。
2. 把「包名与 R 归属不动」写成硬规范（已有：`spec-precheck-moon.json` F-2、各仓 `MODULE.md` 禁止项）。
3. 收掉 P1 重复依赖：`flysdk:base` 只在 `dream-whale.pom` 不含时才显式声明（本轮已按此原则只删 `eventbus`）。

### 3.2 中期（Nexus 全上线 + 两个代表项目接入后）：**评估 D（源码归口）**

启动条件见 §2.3；一旦启动，**只搬源码、不改包名、不改坐标**，以「模块边界 = 发布边界」为唯一验收标准：
- `:foundation-infra` 的 `assembleRelease` 产物与今天的 `dream-whale` 字节码等价（`javap`/ABI dump 对比）；
- 下游 `comp-android` / `smartfactory` / `LivestockFarmingHub` 的 `gradle dependencies` 解析结果与今天一致；
- 用 `kotlinx-binary-compatibility-validator` 出具 `api/*.api` 基线，任何公开签名变更必须显式更新基线文件。

### 3.3 长期（Phase 6 之后）：**才谈「是否真的合成一个 AAR」**

只有当三件事同时成立才值得讨论：① 两个代表项目已完全脱离内嵌 `flyBase`；② `com.swallow.fly.*` 的对外暴露收敛到 `foundation-contracts` 的少数接口；③ 有 ≥2 个大版本的双轨过渡期（`@Deprecated(ReplaceWith)` 保留）。**在此之前，「合并」都不该是目标，「契约化」才是。**

---

## 4. 技术演进路线（Phase 4 ~ Phase 6）

### Phase 3 收口与云端 Nexus 持久化（立即执行）

| 事项 | 内容 | 验收 |
|---|---|---|
| Draft MR 合并顺序 | Phase 2 `!2`（flysdk）/ `!17`（comp-android）→ Phase 3 `gyps`（format-patch 或 GitHub PR）→ `flysdk !3` → `comp !18` | 每个 MR 均 Draft，人工合并；合并后按顺序发布制品 |
| U3 凭据轮换脱敏 | 历史入库凭据在合并前轮换；本轮 `secret_diff_blacklist` 三仓 = 0 | 轮换记录留档，`.env.prod`/local props 不入库 |
| 云端发布 | `FOUNDATION_MAVEN_URL` 条件注册（未配置不出现，`java-platform` 与 `maven-publish` 已就绪）；gyps 本地打包校验使用仓内 `scripts/publish-central-bundle.ps1`，Central Portal 上传经审批后执行 | Central 已出现 `foundation-bom` / `dream-whale` 两个 `3.0.0-alpha03` 制品；GitLab Package Registry 已出现 `base:3.0.0-alpha03` |
| ABI 护栏 | 引入 `kotlinx-binary-compatibility-validator`（`apiValidation`），三仓各出 `api/<module>.api` | `apiCheck` 进 `script_gate.py` 任务列表，签名变更必须显式提交 `.api` 差异 |
| 契约测试固化 | Phase 3 为 129 个；Phase 3.5 为 184 个；alpha03 最终为 gyps 78 / flysdk 37 / comp 138，共 253 个纳入门禁 | 任一仓 `testDebugUnitTest` 退出码 ≠ 0 即阻断 |

### Phase 4 代表项目无痛接入（`smartfactory` 253 `@Route` + `LivestockFarmingHub` 222 `@Route`）

| 步骤 | 内容 | 风险与护栏 |
|---|---|---|
| 4.1 脱离内嵌 `flyBase` | 两个代表项目当前内嵌 `flyBase`（而不是消费 `com.walle.mobile:base`），先改为「BOM + base 坐标」，**不改任何业务代码** | 用 `dependencyInsight` 对比两版解析树；`R` 归属不变 |
| 4.2 路由迁移 | 一次性按工具脚本迁 TheRouter：`@Route` → `com.therouter.router.Route`、`navigation()` 后取 Fragment 改 `createFragment()`、去掉 `@Autowired` 上的 `@JvmField`；smartfactory 289 文件 / LivestockFarmingHub 252 文件（合计 541 文件、341+304 处 ARouter 引用） | 建议**一仓一 PR、一壳一路由表**；`routeMap.json` 条数基线固定（smartfactory 253、LivestockFarmingHub 222），迁移后允许只增不减；保留 `ARouterManager` 门面到下一大版本 |
| 4.3 `sh_factory.db` 与 `AppDataBase` | 代表项目的本地库接入 Room 安全实践：`exportSchema=true` + 显式 `Migration`（不用 `fallbackToDestructiveMigration`）；同步调用改 `suspend` 双轨 | 迁移必须有行为级测试（本轮 `MaterialMigrationBehaviorTest` 用 `sqlite-jdbc` 的范式可直接复用） |
| 4.4 ABI 验收 | 两个项目接入后跑一次全量 `assembleDebug` + 单测，对比接入前后 `routeMap` 与 `R` 引用数 | 引用数只允许不变或减少 |

### Phase 5 持久化与架构深度现代化

| 方向 | 具体动作 | 前置条件 |
|---|---|---|
| MMKV 全面转正 | 先看双写命中率（`MmkvSharedPreferencesAdapter` 的 backend 命中 vs legacy 回落），命中率 ≥ 99% 且稳定 2 个版本后，再关闭 XML 镜像；`FoundationConfig.kvBackend` 保留 `LEGACY_SP_ONLY` 至少一个大版本 | 真机灰度；回滚演练（切 `LEGACY_SP_ONLY` 后数据仍在） |
| 新偏好切 DataStore | 新代码只暴露 `AsyncKeyValueStore`（已有 `BlockingAsyncKeyValueStore` 过渡实现），后续实现 `DataStoreAsyncKeyValueStore`，调用方不改 | `AsyncKeyValueStore` 接口已就位（3 个委托单测） |
| 同步 DB → `suspend`/`Flow` | 业务侧把 `AppDataBaseManager` 的同步方法逐点替换为 `saveSuspend/getSuspend/deleteSuspend`；同步方法保留但打 `@Deprecated` | 主线程查询计数归零（Phase 3 已移除 `allowMainThreadQueries`） |
| 消除 `api(dream-whale)` 隐式透传 | 抽 `foundation-contracts`（纯接口）：`KVStore`、路由门面 `TheRouterCompat`、`HttpResult`/`BaseResponse`、`PageListState`；`flysdk` 依赖 contracts 而非整个 `dream-whale` | 需先完成 ABI 基线；`com.swallow.fly.*` 的公开面要收敛到 contracts 里 |
| 资源与 UI 归口 | `gyps:base` 的 10 个 UI 类迁独立 `ui-kit`（包名仍 `com.hsp.resource.*`），`gyps:base` 变空壳或保留 POM 转发；`:msc`（0 生产源码）降级为资源包 | 下游对 `com.hsp.resource.*` 只有 2 处引用，风险最低 |

### Phase 6 面向未来的演进

| 方向 | 原则 | 不做的事 |
|---|---|---|
| Compose 渐进引入 | 新页面/新组件用 Compose，通过 `:foundation-ui-kit` 的 Compose 变体引入；既有 View 体系保持 | **不回改存量 674 处 `R` 引用**，不改 XML 资源归属 |
| `ui-kit` 按需可选 | 仅当新项目需要时独立引入；老项目继续通过 `dream-whale` 传递 | 不做「全量 UI 重写」式升级 |
| AI-Agent-Friendly 规范升级 | 自动生成/校验：`routeMap.json` 条数基线、`module-manifest.json`、`schemas/*.json`、`api/*.api`（ABI）、依赖版本单一真源（`libs.versions.toml` + BOM 双校验） | 不做「口头规范」，全部落成脚本 + 门禁退出码 |
| 门禁演进 | `script_gate.py` 任务集从 `assembleDebug,testDebugUnitTest` 扩到 `apiCheck`、`dependencyInsight` 快照比对、`routeMap` 基线校验 | 不引入需要凭据的远端发布校验（保持零凭据可跑） |

---

## 5. 决策速查表（给舰长的一页纸）

| 如果你问… | 答案 |
|---|---|
| 要不要现在把两个仓合成一个？ | **不要。** 11,002 + 3,554 次引用是硬墙，收益是一个仓库，成本是三个月返工 |
| 那现在做什么？ | 用 `foundation-bom` 把版本钉死（已做）、把 ABI 护栏加上、把三个制品发到内网 Nexus |
| 什么时候必须把 `gyps` 收回公司？ | 见 §2.3 四条：GitHub 断联影响构建 / 发布需跨仓协调 ≥2 次/月 / 联调漂移事故 ≥2 次/季度 / 维护人 < 1 人 |
| 收回来怎么收？ | **只搬源码、不改包名、不改坐标**：新建 `:foundation-infra`（= 今天 `swallow`），`dream-whale` 坐标保留，`com.swallow.fly.*` 保留，下游 0 改动 |
| 什么时候才谈真合并 AAR？ | Phase 6 之后，且下游已全部走 `foundation-contracts`、双轨过渡满两个大版本 |
| 最容易被忽略的坑？ | ① 改包名让 Phase 2 的 674 处 `R` 限定作废；② `mavenLocal` 漏刷导致本机绿 CI 红（门禁必须 `--refresh-dependencies`）；③ KSP 产物用绝对类名，包名一变字节码全不兼容 |

---

## 6. 附录：本文引用的可核查事实

| 事实 | 出处 |
|---|---|
| `com.swallow.fly.*` 三仓 11,002 次（2,131 + 4,929 + 3,942） | `engineering-feasibility-stage1.md` §1.1 |
| `com.chivalrous.sdk.*` 三仓 3,554 次（121 + 2,894 + 539） | 同上 |
| `R.string.request_data` 628 次 / `AppLocalResource` 607 次 | 同上 §1.2 |
| comp-android Phase 2 重写 674 处 R 限定 | Phase 2 交付记录（`comp_p2_rqual2.py`：380 处包名限定 + 其余显式化，累计 674） |
| `gyps:msc` 0 生产源码 | `find gyps-phase3-wt/msc/src -name "*.kt" -o -name "*.java"` → 仅 2 个测试桩 |
| `gyps:base` 15 文件 / 3,301 LOC；`flysdk:base` 62 文件 / 9,309 LOC | `engineering-feasibility-stage1.md` §2.1 |
| smartfactory `@Route(` 253 次 / LivestockFarmingHub 222 次（本轮只读复扫，`grep -ro "@Route("`，排除 `build/`） | 本轮实测 |
| smartfactory ARouter 289 文件 / LivestockFarmingHub 252 文件 | `engineering-feasibility-stage1.md` §1.3 |
| `com.hsp.resource.*` 下游仅 comp-android 2 处 | 本轮实测（`grep -rl "com.hsp.resource"` 三仓 = 2 文件） |
| `foundation-bom` 历史 18 条 constraints（3.0.0-alpha11 为 20 条公网约束） | `gyps-phase3-wt/foundation-bom/build.gradle`（Moon R2 AC-1 已核） |
| 三仓门禁 exit 0；Phase 3 为 129 单测，Phase 3.5 为 184 单测 | `verify-milestone-a/b/c.json`、`verify-report-3a/3b/3c.json`、Phase 3.5 `verify-report.json` |
| 路由表 app 44 / app-material 36，无串扰；`kapt=0` | `verify-milestone-c.json` 与会话内实测 |
| `flysdk/gradle.properties` 与 `origin/develop` 0 行 diff | `verify-milestone-b.json` |
| Moon R1 CHANGES_REQUESTED → R2 PASS（0/0/0/1 Nit） | `review-report-r1.json` / `review-report-r2.json` |
| `gyps-phase3.patch` 168,276 字节 / 7 commit（未推 GitHub） | Stage 5 交付记录 |

---

> 本文为只读评估，不构成对任何仓库的修改。历史建议中的“把制品发到内网 Nexus”已由 gyps Maven Central 发布进展部分替代；当前有效版本、测试总账与演进决策以 §9 的 `3.0.0-alpha12`（Wave 12 底座 P0/P1 修复与三仓同步）终态为准。

## 7. Phase 3.5 与 3.0.0-alpha03 口径修订

本节为本文的最新事实口径，优先于前文 Phase 3 快照中的历史数字、发布状态和路线描述。

### 7.1 Phase 3.5 已交付的 MVVM/UDF 双轨

Phase 3.5 遵循“原位修复 + 可选新增”原则：不改变下游既有公共包名和方法签名，存量页面获得生命周期与事件语义修复，新页面可采用现代 UDF。

- `NonStickyLiveData` 以全局投递水位避免 `pageStateEvent` 粘性重放。
- `BaseFragment` 使用 `viewLifecycleOwner` 观察；binding 在 `onDestroyView()` 释放；通过 `isViewBindingAvailable`/`withBinding` 守卫异步回调；通过 `dismissLoadingDialogSafely` 安全关闭 loading。
- `BaseUiStateViewModel<S,E>` 以 `StateFlow<S>` 表达可重放状态、以 `Channel<E>` 表达一次性事件；`ModernActivity<VB>` 与 `ModernFragment<VB>` 提供生命周期收集约定。
- `BaseRepository` 增加 `ErrorHandler` seam 与 `safeApiFlow`；flysdk 增加 `BaseResultMappers`（`toHttpResult`、`toNonNullHttpResult`、`toBaseResult`、`BaseResultException`）。
- `dream-whale` 发布面新增 `api(androidx.activity:activity-ktx)`，用于 `ModernActivity` 的 `by viewModels()`（Phase 3.5 为 1.8.1；Wave 11 在 compileSdk 36 与下游零割裂约束下锁定 1.8.2，1.9.0 起 Kotlin 重写使 `onNewIntent(Intent)` 非空，会破坏下游现有 `Intent?` 重载）。

### 7.2 发布与坐标事实

- `io.github.hpuhsp:dream-whale:3.0.0-alpha03` 与 `io.github.hpuhsp:foundation-bom:3.0.0-alpha03` 已通过 GPG 签名与 Central Portal 校验并正式 `PUBLISHED`。
- `com.walle.mobile:base:3.0.0-alpha03` 已进入 GitLab Package Registry，flysdk MR `!6` 已合入 `develop`；comp MR `!21` 与 F-1 修复 MR `!22` 已合入 `develop`。
- 发布流程使用仓内 `scripts/publish-central-bundle.ps1` 生成本地 staging bundle 并校验 POM/sources/javadoc/签名完整性；Central Portal 上传经审批后执行。凭据只从环境变量/受保护 provider 注入，签名、POM、sources/javadoc、Portal 状态均需留证，不得入库。
- 前文 `core-infra`、`enterprise-domain`、`ui-kit` 是逻辑模块边界，不代表三个 artifact 已分别云端发布；当前已核实的发布物以 `dream-whale`、`foundation-bom`、`com.walle.mobile:base` 的实际状态为准。

### 7.3 测试与复审台账

- Phase 3：129 项离线测试（gyps 16 / flysdk 13 / comp 100）。
- Phase 3.5：184 项离线测试（gyps 50 / flysdk 24 / comp 110）。两组数字按阶段分别保留，不混用。
- Phase 3 Round 2 与 Phase 3.5 Round 2 是两次独立复审；Phase 3.5 Round 1 为 `CHANGES_REQUESTED`（1 Blocker / 1 Major / 1 Minor / 2 Nit），修复后 Round 2 为 `PASS`（0/0/0/0）。
- 历史 `phase3.patch` 应用流程已废弃：当前三仓统一基于 `develop` 的 `3.0.0-alpha12` 版本与 `gradle/libs.versions.toml` 对齐；本地发布包校验使用仓内 [`scripts/publish-central-bundle.ps1`](../scripts/publish-central-bundle.ps1)。

### 7.4 交付边界

Phase 3.5 三仓代码门禁已通过；smartfactory 与 LivestockFarmingHub 仍属于后续独立接入。接入前必须增加 `pageStateEvent` 去粘性回归、binding 回调守卫扫描、routeMap/ABI/Storage/Room Migration 契约验证。本文不把代表项目接入、flysdk alpha 联调或历史 U3 凭据轮换写成已完成事项。

## 8. 3.0.0-alpha03 历史审查基线（已由 §9 3.0.0-alpha12 终态 supersede）

本节保留 alpha03 的历史审查证据；当前有效的版本、合入状态、测试规模和架构演进事实以 §9 的 alpha12 口径为准。

### 8.1 三仓版本、合入与制品

| 仓库 | 最终事实 | 验证结果 |
|---|---|---|
| gyps | `io.github.hpuhsp:dream-whale:3.0.0-alpha03`、`io.github.hpuhsp:foundation-bom:3.0.0-alpha03`；本地分支 `feat/arch-p0p1-3.0.0-alpha03` @ `5cf2756` | Central deployment `4610e088-21fd-4b97-aeef-1bb63fb23621` 为 `PUBLISHED`；`:swallow` 78/78 全绿。GitHub `develop/master` 仍为旧线 `0de02b1`，alpha03 尚未同步远端源码。 |
| flysdk | `com.walle.mobile:base:3.0.0-alpha03`；MR `!6` 已 squash 合入 `develop`，HEAD `3053fa75`；保留 `canary/3.0.0-alpha03` @ `4e5700d` | GitLab Package Registry package `45`；`:base` 37/37 全绿，`kapt=0`。 |
| comp-android | MR `!21` 与 F-1 修复 MR `!22` 已 squash 合入 `develop`，最终 HEAD `908131c6` | `:app` 102/102、`:app-material` 36/36，共 138/138；CI `#17265` 全绿；`kapt=0`，routeMap `44/36`。 |

三仓 alpha03 最终实测合计 **253/253**：gyps 78 + flysdk 37 + comp 138。这里明确区分“gyps 制品已在 Central 发布”和“gyps GitHub 源码尚未合入 develop”，避免把两者混为一谈。

### 8.2 P0/P1 设计模式落地

- **Builder**：`FoundationConfig` 成为不可变配置快照，`GlobalConfigModule` 退化为薄 Module；保留旧 Builder/签名以守住 ABI。
- **Strategy**：`ErrorMapper`/`ErrorDisplayStrategy` 默认 `NoOp`，Toast 仅显式 opt-in；`CryptoProvider` 将协议实现与配置解耦；`RetryPolicy` 区分 `None` 与幂等重试。
- **SafeBodyBuffer**：只负责 256KB `BuildConfig.DEBUG` 日志预览；真实请求加密与响应解密读取完整 body。F-1 的 >1.2MB 请求/响应回归已通过，避免有界预览截断业务协议。
- **Facade + KSP**：`FlyGlideModule` 与 `ImageLoader` 门面迁入 flysdk:base，comp 移除空转 `ksp(glide.ksp)`；`ARouterManager.isDebug` 改由 `FoundationConfig.isDebug` 提供；`KVStoreFactory.ensureInitialized` 修复空 context 风险。
- **UDF 样板与守卫**：`DeviceRunRecordActivity`、`CountersignedFragment` 对齐 `BaseUiStateViewModel`/`ModernActivity`/`ModernFragment`/`safeApiFlow`；`ArchGuardrailContractTest` 冻结双壳 509 个同名 Kotlin 文件基线，并守卫 EventBus、`observe(this)`、硬编码密钥和盲重试不得新增。

### 8.3 最终审查与后续边界

Moon 最终 R2：`verdict=PASS`，Blocker 0 / Major 0 / Minor 0 / Nit 0；唯一 Major F-1 已通过完整 body 读取与双壳 >1MB 回归测试闭环。后续仍保留以下非阻断演进项：

1. 4 处遗留 `Glide.with` 逐步迁移至 `ImageLoader` 门面。
2. 双壳 509 个同名文件的共享化；当前只冻结“禁净增”基线。
3. Wave 4 再评估 `easypermissions`/`mmkv-static` 的 `api` 收窄。
4. `smartfactory` / `LivestockFarmingHub` 推广接入；接入前执行路由、UDF 事件语义、binding 回调、ABI、Storage 和 Room Migration 回归。

所有密钥均只以 `BuildConfig`/受保护 provider 名称表达，本文不包含真实密钥、Token 或密码。

## 9. 3.0.0-alpha12（Wave 12 底座 P0/P1 修复与三仓同步）最终协调事实与演进状态

### 9.1 四坐标 gyps 底座

`gyps` `3.0.0-alpha12` 已由四件套组成：

- `io.github.hpuhsp:dream-whale:3.0.0-alpha12`
- `io.github.hpuhsp:foundation-contracts:3.0.0-alpha12`
- `io.github.hpuhsp:foundation-legacy-compat:3.0.0-alpha12`
- `io.github.hpuhsp:foundation-bom:3.0.0-alpha12`

四坐标已通过 Maven Central Portal 校验并正式 `PUBLISHED`，deployment `884703cc-7039-4b03-bdb3-31965270b162`；repo1.maven.org 四坐标 13 个核心产物全部 HTTP 200，`foundation-bom` POM 0 命中 `com.walle.mobile`。`origin/develop` 已快进至 `df16495e8e58807173a3bd5e054c02e74d50e2d2`，附注 Tag `3.0.0-alpha12`（对象 `f2cc348205d44198627b24b79eae5faac14a1496`）；`master` 仍为 `0de02b1de51e79add9ff0e6c071a736b5acf5c7a` 未触碰。Wave 12 在 `gyps` 完成底座 P0/P1 修复：默认错误监听不再静默（委托 `ResponseErrorListenerImpl(config.errorMapper, config.errorDisplayStrategy)`）、移除 `okhttp3.internal.and` 并审计 OkHttp 5 consumer rules、`printHttpLogLevel` 默认随 `isDebug` 联动且显式覆盖优先、`DefaultFormatPrinter` 统一 `Timber.tag`、`TimeoutCallAdapterFactory`/`DefaultErrorMapper`/`RequestInterceptor`/`CharacterHandler.xmlFormat` 健壮性、`imageLoaderInterceptor` 与 Glide 模块边界文档化；新增 `Wave12CoreFixesContractTest` 12 项；工具链沿用 Wave 11 的 Kotlin 2.4.21（根 `buildscript` 显式 KGP 2.4.21）、KSP 2.3.16、lifecycle 2.11.1、startup-runtime 1.2.0、navigation 2.10.2、MMKV 2.5.0、activity-ktx 1.8.2、core-ktx 1.18.0、okhttp 5.4.0、glide 5.0.7；延续目标 4 模块 100% 纯 Kotlin 化（0 `.java`）。

### 9.1.1 双独立坐标与新项目彻底干净闭环边界

- `dream-whale:3.0.0-alpha12` 是干净核心坐标：彻底剥离 `foundation-legacy-compat`、5 项老库（`eventbus`/`easypermissions`/`utilcodex`/`multidex`/`lifecycle-common-java8`）、`immersionbar`、`org.apache.http.legacy`、`legacy.support.v4`、5 项敏感 Manifest 权限（仅留 `INTERNET` + `ACCESS_NETWORK_STATE`）、14 个老基类/危险壳类及对应 ProGuard 规则；`BaseApplication` 改继承 `android.app.Application`；Wave 12 修复默认错误监听、日志默认安全、OkHttp 5 内部 API 与网络/日志健壮性（`DaggerAppComponent*` clean 后或排除 `build/` 为 0、目标 4 模块 0 `.java`）。
- `com.walle.mobile:base:3.0.0-alpha12`（`flysdk:base`）在 Wave 9 消除 `:base` 内仅剩的 5 处 `utilcodex` 调用并**彻底移除 `api(libs.foundation.legacy.compat)`**，Wave 11 移除 0 引用 `fastjson:1.2.48`，Wave 12 升级消费 `gyps 3.0.0-alpha12` 并发布 package `55`（MR `!14`，`develop@1c5d37047968e04549c7d20a91c02ad445923e08`（squash `8beb8033`），Tag `canary/3.0.0-alpha12` 对象 `b7b1d11a`；回读 POM `foundation-legacy-compat` 与 `fastjson` 均 0 命中，12 文件匿名 pom/aar HTTP 200）。因此，**现在不仅直连 `dream-whale` 的新项目干净，即使经由 `flysdk:base`（`com.walle.mobile:base:3.0.0-alpha12`）创建的新企业项目也是 100% 彻底干净**（无 `foundation-legacy-compat`/`fastjson` 传递、无 `utilcodex`/`EventBus`/`EasyPermissions`/`ImmersionBar`、无 5 项敏感 Manifest 权限）。
- `foundation-legacy-compat:3.0.0-alpha12` 通过 `compileOnly project(':swallow')` 编译（POM 不绑定 `dream-whale`），保包名承接 14 个老基类/壳类、5 项老库 + `immersionbar`、5 项敏感 Manifest 权限与对应 ProGuard 规则（含已转 Kotlin 的 `SSLSocketClient`）；**仅由老业务项目（`comp-android`、`smartfactory`、`LivestockFarmingHub`）在各自 `app/build.gradle` 显式引入**。
- `foundation-bom:3.0.0-alpha12` 只管理公网坐标（gyps 自身坐标 + 公网三方基础设施），不包含任何公司内网私有坐标。

三层 `3.0.0-alpha12` 验证总账为 **339/339**：gyps `:foundation-contracts` **10/10** + `:swallow` **110/110**（含 `Wave12CoreFixesContractTest` 12 项）+ `:foundation-legacy-compat` **32/32**（共 **152/152**），flysdk `:base` **43/43**，comp-android `:app` **105/105** + `:app-material` **39/39**。上一基线 `3.0.0-alpha11` 的三仓 327/327（gyps 140）作为历史记录保留。

> **口径说明（3.0.0-alpha12 终态，延续 alpha11 工具链与纯 Kotlin 化口径）**：①「100% 纯 Kotlin 化」指 4 个发布/示例目标模块（`foundation-contracts`、`swallow`、`foundation-legacy-compat`、`app`）0 `.java`；未发布 `base` 模块（`published:false`）仍保留 5 个历史 Java widget（`BadgeView.java`、`MySegmentTabLayout.java`、`drop/{DropCover,DropFake,DropManager}.java`），不在本轮范围。②`DaggerAppComponent* = 0` 的检验口径为执行 `clean` 后的构建产物或排除 `build/` 的全工作区扫描。③`smartfactory` / `LivestockFarmingHub` 推广模板的 routeMap、重复文件、存量守卫数字按仓自建，不套用 `comp-android` 的 `44/36`、`509` 等专属基线。


### 9.1.2 Wave 11/12 工具链与核心依赖矩阵

| 组件 | 锁定版本 | 备注 |
|---|---|---|
| Kotlin (KGP) | **2.4.21** | 根 `buildscript` 显式 `classpath org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21`（覆盖 AGP 9.5.3 内置 KGP 2.2.10，匹配 Kotlin 2.4 元数据） |
| KSP | **2.3.16** | 最新稳定；无 2.4.x 版本，与 Kotlin 2.4.21 实测兼容 |
| AGP / Gradle / JDK | **9.5.3 / 9.6.0 / 21** | compileSdk/targetSdk 36，minSdk 24，JVM target 17 |
| lifecycle | **2.11.1** | 与 compileSdk 36 兼容 |
| startup-runtime | **1.2.0** | `foundation-bom` 约束 |
| navigation | **2.10.2** | 与 compileSdk 36 兼容 |
| MMKV | **2.5.0** | API / ProGuard / SO 兼容专项核验通过（`MmkvSharedPreferencesAdapter` 无需代码改动） |
| activity-ktx | **1.8.2（降级）** | 1.9.0 起 Kotlin 重写使 `onNewIntent(Intent)` 非空，破坏 comp-android 现有 `Intent?` 重载；1.8.2 为零割裂最高稳定版 |
| core-ktx | **1.18.0（降级）** | 1.19.x/1.20.0 `minCompileSdk=37`；1.18.0 为 compileSdk 36 最高稳定版 |
| okhttp / logging-interceptor | **5.4.0（降级）** | `okhttp-android` 5.5.x `minCompileSdk=37`；5.4.0 为 compileSdk 36 最高稳定版；`foundation-bom` 20 条约束已同步 |
| glide / glide-ksp / okhttp3-integration | **5.0.7（降级）** | 5.0.9/5.0.10 `minCompileSdk=37`；5.0.7 为 compileSdk 36 最高稳定版 |

### 9.2 下游协调状态

| 层级 | alpha12 状态 | 证据 |
|---|---|---|
| flysdk | `com.walle.mobile:base:3.0.0-alpha12`，package `55`，MR `!14` squash 合入，`develop@1c5d37047968e04549c7d20a91c02ad445923e08`（squash `8beb8033`）；Tag `canary/3.0.0-alpha12`（对象 `b7b1d11a`） | `:base` **43/43**、`:app:compileDebugKotlin` 通过，`kapt=0`；0 业务源码改动；回读 POM 0 命中 `foundation-legacy-compat` 与 `fastjson`，12 文件匿名 pom/aar HTTP 200。 |
| comp-android | MR `!31` 已合并入 `develop@d8c1661727b4eae994fe40343052b1d83f7af1c6`（squash `f8501203`），CI Pipeline `18955` success | `:app` **105/105** + `:app-material` **39/39**（`--refresh-dependencies`，9m7s）全绿；双壳 `lintDebug`/`assembleDebug` 通过（3m44s）；`kapt=0`、routeMap `44/36`；显式声明 `dream-whale` + `foundation-legacy-compat`，0 业务源码改动，M-1 门禁通过；dependencyInsight base/dream-whale/foundation-bom 均 `3.0.0-alpha12`。 |
| 业务接入 | 双轨净界 | **直连 `dream-whale` 或经由 `flysdk:base:3.0.0-alpha12` 创建的新项目均 100% 彻底干净（`fastjson:1.2.48` 已彻底移除）；`foundation-legacy-compat` 仅由老业务项目（`comp-android`、`smartfactory`、`LivestockFarmingHub`）在各自 `app/build.gradle` 显式引入；`foundation-bom` 只管理公网坐标。** |

### 9.3 演进阶段更新

| 阶段 | 当前状态 |
|---|---|
| Phase 3/3.5 | MVVM/UDF、持久化、KSP、TheRouter、契约测试与零破坏兼容基线已完成。 |
| Wave 4 ~ Wave 9 | contracts 纯 JVM 解耦、legacy-compat 过渡桥、`api` 31→15、R8 consumer rules、App Startup/Hilt 声明式入口、Hilt attachBaseContext 初始化前置、下载资源安全、MMKV 多进程可配、256KB 请求日志上限、主源码 `!!` 清零、权限/事件/显示/应用信息扩展能力、新代码架构守卫、双独立坐标剥离及 `foundation-bom` 纯公网化 / `flysdk:base` 脱钩已落地。 |
| Wave 10 Hilt 细节收敛与纯 Kotlin 化（`3.0.0-alpha10`） | 移除 `AppModule`/`AppRoomModule`/`RepositoryModule` 3 处冗余 `@Provides`、清理 `AppDelegate` 及示例 `app` 3 文件无效 `@Singleton`、移除 `AppComponent` `@Component`/`@Singleton`/`@Component.Builder` 消除死代码 `DaggerAppComponent` 生成、`AppDataBaseManager`/`LocalShareResource` companion 标 `@Deprecated`；`Preconditions`/`AppManager`/`SSLSocketClient` 全部转为 Kotlin（`@JvmStatic` 保留 ABI），目标 4 模块 `.java` 源文件彻底归零（0 个）；`flysdk`/`comp-android` 升 `3.0.0-alpha10`，三仓 **327/327** 全绿。 |
| Wave 11 工具链与核心依赖对齐（`3.0.0-alpha11`） | Kotlin 2.4.21（根 KGP 2.4.21）、KSP 2.3.16、lifecycle 2.11.1、startup 1.2.0、navigation 2.10.2、MMKV 2.5.0；activity-ktx 1.8.2 / core-ktx 1.18.0 / okhttp 5.4.0 / glide 5.0.7（受 compileSdk 36 或下游零割裂约束的降级）；`flysdk` 移除 0 引用 `fastjson:1.2.48` 并发布 package `54`；`comp-android` 对齐工具链后零业务源码改动通过；三仓 **327/327** 全绿。 |
| Wave 12 底座 P0/P1 修复与三仓同步（`3.0.0-alpha12`） | 默认错误监听不再静默、OkHttp 5 内部 API 清理与 consumer rules 审计、`printHttpLogLevel` 随 `isDebug` 联动且显式优先、`DefaultFormatPrinter` 统一 Timber、`BaseApplication`/`LoggerExt` 日志默认安全、`TimeoutCallAdapterFactory`/`DefaultErrorMapper`/`RequestInterceptor`/`CharacterHandler.xmlFormat` 健壮性补齐、`imageLoaderInterceptor`/Glide 模块边界文档化；新增 `Wave12CoreFixesContractTest` 12 项；gyps 发布四坐标 alpha12（package repo1 13 HTTP 200），`flysdk` 发布 package `55`（MR `!14`），`comp-android` MR `!31`/Pipeline `18955` success；三仓 **339/339** 全绿。 |
| 下一波 | 以 `3.0.0-alpha12` 基线推进 `smartfactory`/`LivestockFarmingHub` 接入；冻结 `gyps 3.x` 暂不拆包，`ManifestParser` 去反射与 `swallow` 拆包留待 `4.0.0`。 |

Wave 5~Wave 9 分别完成 `FoundationConfig` 前置安装、下载/MMKV/日志/空安全精炼、现代扩展能力、双独立坐标分治与 `3.x` 收官净化；Wave 10（`3.0.0-alpha10`）完成 Hilt 绑定细节收敛与目标 4 模块 100% 纯 Kotlin 化；Wave 11（`3.0.0-alpha11`）完成工具链与核心依赖最新稳定版对齐并彻底移除 `flysdk` 0 引用 `fastjson:1.2.48`（327/327 历史基线）；Wave 12（`3.0.0-alpha12`）完成底座 P0/P1 修复、三仓同步发版与文档/契约收口，三仓合计 **339/339** 全绿交付。

### 9.4 架构判断

`3.0.0-alpha12` 继续验证“逻辑统一底座 + 物理模块化分治”：契约层负责纯接口与跨平台边界，`dream-whale` 负责干净 Android 基础实现，`foundation-bom` 只管理公网坐标，`flysdk:base` 负责干净企业能力，legacy-compat 仅由老业务项目显式引入，业务壳保持独立。该结构让版本统一、发布边界和下游兼容同时成立，避免硬合并造成包名、资源和 KSP 产物级联重构。综合评分为 **8.6 / 10**，决策为冻结 `gyps 3.x`，暂不拆包破冰；代表项目推广在 `3.0.0-alpha12` 基线推进，结构性拆包动作留待 `4.0.0`。

## 10. Wave 12 配套文档索引

- [移动端 3.x 架构守卫规则文档](./GUARDRAIL_RULES_3X.md)：冻结双壳存量基线、CI/单测门禁、红线与“只减不增”迁移规则。
- [3.x → 4.x AI Agent 标准化开发参考手册](./AI_AGENT_3X_TO_4X_HANDBOOK.md)：提供声明式配置、UDF、Repository、权限、事件、存储和 TheRouter 的唯一推荐写法，以及 4.0 平滑演进自检清单。
