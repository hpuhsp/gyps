# 3.0.0-alpha04：兼容桥模块自身的 consumer rules（依赖库自带规则随 AAR 合并）
# 仅保留标记类，不额外引入混淆约束。
-keep class com.swallow.fly.legacy.compat.LegacyCompatMarker { *; }

#===================================== 3.0.0-alpha08：从 dream-whale 迁出的老基类/老库规则 ====================#
# BaseActivity 反射成员（保包名迁入 legacy-compat）
-keep class com.swallow.fly.base.view.BaseActivity { *; }
-keepclassmembers class com.swallow.fly.base.view.BaseActivity { *; }
-keepnames class com.swallow.fly.base.view.BaseActivity { *; }
-keepclassmembernames class com.swallow.fly.base.view.BaseActivity { *; }

############ EventBus ##############
-keepattributes *Annotation*
-keepclassmembers class * {
    @org.greenrobot.eventbus.Subscribe <methods>;
}
-keep enum org.greenrobot.eventbus.ThreadMode { *; }
-keepclassmembers class * extends org.greenrobot.eventbus.util.ThrowableFailureEvent {
    <init>(java.lang.Throwable);
}

############ EasyPermission ##############
-keepclassmembers class * {
    @pub.devrel.easypermissions.AfterPermissionGranted <methods>;
}

# 兼容示例 GlobalConfiguration（已迁入 legacy-compat）
-keep class com.swallow.fly.base.app.config.GlobalConfiguration { *; }

# 历史 App 中可能通过 org.apache.http.legacy 接口引用（R8 容忍缺失）
-dontwarn org.apache.http.**
