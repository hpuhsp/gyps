# 3.0.0-alpha04：兼容桥模块自身的 consumer rules（依赖库自带规则随 AAR 合并）
# 仅保留标记类，不额外引入混淆约束。
-keep class com.swallow.fly.legacy.compat.LegacyCompatMarker { *; }
