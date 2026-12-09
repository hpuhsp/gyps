# app（`com.swallow.gyps`）

唯一 **application** 模块：`apply plugin: 'therouter'`，负责生成并合并 `routeMap.json`。

## 职责
- 应用壳、启动页、Demo 业务
- TheRouter 插件在此应用（库模块不允许）
- 生成 `app/src/main/assets/therouter/routeMap.json`（跨模块路由表，顶层为 JSON **数组**）

## 验证
```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest        # 含 route 契约单测
```

## 路由规范
- 新增页面：`@Route(path = "/模块名/页面名")`，path 全局唯一
- 参数：`@Autowired` 字段，**不要加 `@JvmField`**
- Fragment：`TheRouter.build(path).createFragment<T>()`，禁止 `navigation() as? Fragment`
- Uri 跳转：`TheRouterCompat.build(uri)`（TheRouter 1.4.0-rc1 无 `build(Uri)`）

## 禁止
- 禁止 `kapt`
- 禁止把 `therouter` 插件应用到库模块
- 禁止手工编辑 `routeMap.json`（构建产物，改路径请改注解）
