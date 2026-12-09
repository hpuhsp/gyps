# base（`com.hsp.resource`）

`api` 依赖 `:swallow`，是业务 App（comp-android / smartfactory / LivestockFarmingHub）直接消费的公共基座。

## 职责
- 多状态布局（`MultiStateView`）、通用 Adapter/Divider/Widget、常用扩展
- **路由门面**：`com.hsp.resource.router.ARouterManager`（`init` / `inject` / `build(path)`）
- **路由兼容层**：`com.hsp.resource.router.TheRouterCompat`（`build(Uri)` / `createFragment<T>(path)`）

## 依赖方向
`app → base → swallow`（单向，不允许反向引用）

## 验证
```bash
./gradlew :base:assembleDebug
./gradlew :base:testDebugUnitTest
```

## 禁止
- 不要在库模块应用 `therouter` 插件（TheRouter 只允许在 application 模块应用）
- 不要在 `@Autowired` 字段上加 `@JvmField`（KSP 生成空 key，注入静默失效）
- 不要新增 `kapt`；处理器一律 KSP
