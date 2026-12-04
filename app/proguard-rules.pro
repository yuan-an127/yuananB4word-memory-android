# ============================================================
# WordMemoryApp ProGuard / R8 规则
# ============================================================

# ---------- 实体类：Room 通过反射/字段访问，必须保留 ----------
-keep class com.zsy.wordmemoryapp.Word { *; }
-keep class com.zsy.wordmemoryapp.ReviewRecord { *; }

# ---------- DeepSeek API 的 Gson 数据模型 ----------
-keep class com.zsy.wordmemoryapp.DeepSeekApi$* { *; }

# ---------- Gson ----------
-keepattributes Signature
-keepattributes *Annotation*
-keep class com.google.gson.** { *; }
-dontwarn com.google.gson.**

# ---------- Room ----------
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-dontwarn androidx.room.paging.**

# ---------- WorkManager ----------
-keep class * extends androidx.work.Worker { *; }
-keep class * extends androidx.work.ListenableWorker { *; }

# ---------- 广播接收器（通知栏「稍后复习」） ----------
-keep class com.zsy.wordmemoryapp.ReviewSnoozeReceiver { *; }

# ---------- 保留行号，方便崩溃定位 ----------
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
