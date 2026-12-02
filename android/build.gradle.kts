// 顶层构建文件：只声明插件版本，具体配置在 ChemPractice/build.gradle.kts
// 工具链对齐：Gradle 9.5 / JDK 25 / AGP 9 / Kotlin 2.2
plugins {
    id("com.android.application") version "9.0.0" apply false
    // AGP 9 内置 Kotlin：不再声明 org.jetbrains.kotlin.android（会与 AGP 注册的 kotlin extension 撞名）
    // Kotlin 版本由 Compose/Serialization 插件版本（2.2.0）与 AGP 内置编译器共同决定
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.0" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.2.0" apply false
    // KSP 版本须与 AGP 9 内置 KGP（2.2.10）严格对齐；Room 用 KSP 而非 kapt
    id("com.google.devtools.ksp") version "2.2.10-2.0.2" apply false
}
