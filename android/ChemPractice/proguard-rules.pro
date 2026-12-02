# 保留 kotlinx.serialization 生成的 companion（若日后开启 minify）
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**

# Room
-keep class * extends androidx.room.RoomDatabase { *; }
