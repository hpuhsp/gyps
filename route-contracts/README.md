# route-contracts

给人和 AI agent 共用的路由契约。**以构建产物 `app/src/main/assets/therouter/routeMap.json` 为唯一真源**，本目录只描述约束与校验方式，不复制路由表。

## 文件
- `README.md`：命名规范、参数约定、校验方式
- `route-schema.json`：`routeMap.json` 的 JSON Schema（顶层数组，元素含 `path`）

## path 命名规范
```
/模块名/页面名          例：/main/home、/order/detail
```
- 全小写，单词用 `-` 或直接拼接，**不要**用大写和下划线
- 全局唯一；同一 path 出现在两个模块属于构建级缺陷
- 已发布 path 视为公共契约，改名必须走弃用过渡（保留旧 path 转发）

## 参数约定
- 参数名 = `@Autowired` 字段名，驼峰
- 基础类型/String 直接注入；对象用 `@Autowired` + 可序列化类型
- 路由携带的必填参数写进本目录的 schema 补充说明（按业务模块建 `<module>.json`）

## 校验
```bash
./gradlew :app:testDebugUnitTest --tests "com.swallow.gyps.contract.RouteContractTest"
```
校验项：
1. `routeMap.json` 存在且为 JSON 数组
2. 每个元素有非空 `path`
3. path 以 `/` 开头
4. path 全局无重复

## Fragment / Uri 两条硬规则
- Fragment：`TheRouter.build(path).createFragment<T>()`（`navigation()` 返回 Unit，`as? Fragment` 恒为 null）
- Uri：`TheRouterCompat.build(uri)`（TheRouter 1.4.0-rc1 无 `build(Uri)`）
