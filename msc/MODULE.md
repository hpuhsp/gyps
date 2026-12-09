# msc（`com.hsp.msc`）

## 职责
- 讯飞语音（`assets/iat`、`assets/iflytek`、`jniLibs`）与语音识别相关封装
- 不承载业务 UI，不注册路由

## 依赖方向
`app → msc`；msc 不依赖 base

## 验证
```bash
./gradlew :msc:assembleDebug
```

## 禁止
- 不要在此模块引入 `kapt` 或 `therouter` 插件
- `assets` / `jniLibs` 为运行期依赖，改名或迁移前必须确认讯飞 SDK 的固定路径要求
