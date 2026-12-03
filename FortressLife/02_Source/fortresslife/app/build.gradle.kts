import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// ============================================================
// 版本与签名（v2.0 P1）
// 版本外置到 gradle.properties，CI 可用 -Pfortresslife.versionCode=... 覆盖。
// 签名材料只允许来自环境变量或 gitignore 掉的 keystore.properties，
// **绝不在仓库里放任何私钥、口令或 base64 密钥**。
// ============================================================
val appVersionCode: Int = (project.findProperty("fortresslife.versionCode") as String?)
    ?.toIntOrNull() ?: 2
val appVersionName: String = (project.findProperty("fortresslife.versionName") as String?)
    ?: "2.0.0"

val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

fun signingValue(propertyKey: String, envKey: String): String? =
    (System.getenv(envKey) ?: keystoreProps.getProperty(propertyKey))?.takeIf { it.isNotBlank() }

val releaseStoreFile = signingValue("storeFile", "FORTRESSLIFE_KEYSTORE")
    ?.let { rootProject.file(it) }
val releaseStorePassword = signingValue("storePassword", "FORTRESSLIFE_KEYSTORE_PASSWORD")
val releaseKeyAlias = signingValue("keyAlias", "FORTRESSLIFE_KEY_ALIAS")
val releaseKeyPassword = signingValue("keyPassword", "FORTRESSLIFE_KEY_PASSWORD")

val hasReleaseSigning: Boolean = releaseStoreFile?.exists() == true &&
    releaseStorePassword != null && releaseKeyAlias != null && releaseKeyPassword != null

android {
    namespace = "com.fortresslife.foundlife"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.fortresslife.foundlife"
        minSdk = 26            // Android 8.0，java.time 原生可用，无需 desugaring
        targetSdk = 35
        versionCode = appVersionCode
        versionName = appVersionName

        // 只提供简体中文：避免把 androidx 全语言资源打进包
        resourceConfigurations.addAll(listOf("zh"))
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("fortressRelease") {
                storeFile = releaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        debug {
            // 不追加 .debug 后缀：交付包名必须精确为 com.fortresslife.foundlife
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("fortressRelease")
            }
            // 不做任何符号上传/崩溃上报（无网络）
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = false   // 不需要 BuildConfig 里的任何环境开关
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/LICENSE*",
                "/kotlin/**",
                "DebugProbesKt.bin"
            )
        }
    }

    // 截图测试的输出目录：默认 build/screenshots，`-PshotDir=...` 可改
    tasks.withType<Test>().configureEach {
        systemProperty(
            "fortresslife.shotDir",
            (project.findProperty("shotDir") as String?)
                ?: layout.buildDirectory.dir("screenshots").get().asFile.absolutePath,
        )
        // B6：golden 指纹基线入库路径；-PupdateGolden=true 时重新生成基线
        systemProperty(
            "fortresslife.goldenDir",
            layout.projectDirectory.dir("src/test/resources/golden").asFile.absolutePath,
        )
        systemProperty(
            "fortresslife.updateGolden",
            (project.findProperty("updateGolden") as String?) ?: "false",
        )
    }

    testOptions {
        unitTests {
            isReturnDefaultValues = true
            isIncludeAndroidResources = true
        }
    }

    lint {
        abortOnError = true
        checkDependencies = true
        warningsAsErrors = false
        // 本作刻意不引入依赖更新检查（离线开发）
        disable += setOf("GradleDependency", "AndroidGradlePluginVersion", "NewerVersionAvailable")
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    // ---- 基础 ----
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)

    // ---- UI（Compose BOM 统管版本）----
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.navigation.compose)

    // ---- 本地存储 / 序列化 ----
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.datastore.preferences)

    // ---- 本地提醒 / 桌面小组件（v3.0 Phase B）----
    // 两者都是纯本地能力：WorkManager 只排本机定时任务，Glance 只渲染桌面控件。
    // 它们不会、也不能建立网络连接（Manifest 仍无 INTERNET）。
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.glance.appwidget)

    // ---- PDF：不引入第三方库 ----
    // 使用平台 android.graphics.pdf.PdfDocument + Canvas 自绘排版。
    // 原因：iText 为 AGPL（商用需付费授权），PdfBox-Android 体积大且中文字体嵌入繁琐。

    // ---- 调试 ----
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    // ---- 测试 ----
    testImplementation(libs.junit4)
    testImplementation(libs.truth)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation("androidx.test:core-ktx:1.6.1")
    testImplementation("androidx.test.ext:junit:1.2.1")
    // 页面截图：在 JVM 里跑真实 Compose 渲染管线，用 Skia 光栅化出 PNG
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation("androidx.compose.ui:ui-test-junit4")
}

// ============================================================
// 红线网关：构建期强制「零联网 + 依赖白名单」（v2.0 P1 加固）
//
// v1.0 的网关只扫 src/main/java 的 `import xxx` 与 `https?://` 字面量，
// 且只挂 preBuild：全限定名调用、构建脚本里夹带的坐标、assets 里的网络地址、
// 以及 `./gradlew test`（不经过 preBuild）全部绕过。
// ============================================================
val manifestFile = layout.projectDirectory.file("src/main/AndroidManifest.xml")
val srcRoot = layout.projectDirectory.dir("src")
val appScript = layout.projectDirectory.file("build.gradle.kts")
val rootScript = rootProject.layout.projectDirectory.file("build.gradle.kts")
val settingsScript = rootProject.layout.projectDirectory.file("settings.gradle.kts")
val versionCatalog = rootProject.layout.projectDirectory.file("gradle/libs.versions.toml")

val verifyOffline by tasks.registering {
    group = "verification"
    description = "红线校验：Manifest 权限、依赖白名单、被禁 SDK、源码/资源 URL 字面量"

    inputs.file(manifestFile)
    inputs.dir(srcRoot)
    inputs.file(appScript)
    inputs.file(rootScript)
    inputs.file(settingsScript)
    inputs.file(versionCatalog)

    doLast {
        val problems = mutableListOf<String>()

        // ---------- 1. Manifest 权限（XML 注释先剥掉） ----------
        // `tools:node="remove"` 是「把依赖库合并进来的权限拿掉」的声明，不是授予权限；
        // 扫描前先移除这类元素，再检查剩余声明。例如 WorkManager 会合并
        // ACCESS_NETWORK_STATE，我们在 Manifest 里显式移除它。
        val manifest = manifestFile.asFile.readText()
            .replace(Regex("<!--[\\s\\S]*?-->"), "")
        val declaredManifest = manifest.replace(
            Regex("<uses-permission[^>]*tools:node=\"remove\"[^>]*/>"),
            "",
        )
        listOf(
            "android.permission.INTERNET",
            "android.permission.ACCESS_NETWORK_STATE",
            "android.permission.ACCESS_WIFI_STATE",
        ).forEach { permission ->
            if (declaredManifest.contains(permission)) {
                problems += "AndroidManifest 声明了被禁权限：$permission"
            }
        }
        // 反向断言：必须真的用 tools:node="remove" 把 WorkManager 合并的联网权限拿掉
        val networkRemoval = Regex(
            "<uses-permission[^>]*ACCESS_NETWORK_STATE[^>]*tools:node=\"remove\"[^>]*/>"
        )
        if (!networkRemoval.containsMatchIn(manifest)) {
            problems += "AndroidManifest 必须用 tools:node=\"remove\" 移除 WorkManager 合并的 " +
                "ACCESS_NETWORK_STATE（否则 APK 合并清单会带上联网权限）"
        }

        // ---------- 2. 源码 / assets：被禁 SDK 与 URL ----------
        // 不只匹配 `import xxx`：全限定名调用同样拦截。
        val bannedTokens = listOf(
            "okhttp3.", "retrofit2.", "com.squareup.okhttp", "com.android.volley",
            "com.google.firebase", "com.google.android.gms.analytics",
            "com.google.android.gms.ads", "com.umeng.", "com.tencent.stat",
            "com.tencent.bugly", "com.bytedance.", "com.appsflyer.",
            "com.facebook.", "com.unity3d.ads", "com.tencent.mmkv",
            "io.coil.", "com.bumptech.glide",
        )
        val urlLiteral = Regex("https?://")
        // XML 里的 http://schemas.android.com 是命名空间而非网络地址，
        // 因此 URL 扫描只覆盖 Kotlin / Java / JSON 业务文本。
        val urlExtensions = setOf("kt", "java", "json")
        val redLineTests = setOf("RedLineStaticTest.kt", "ContentSchemaTest.kt")

        srcRoot.asFile.walkTopDown()
            .filter { it.isFile }
            .forEach { file ->
                val text = file.readText()
                // 红线单元测试自身会列举禁用词作为断言数据，跳过以免自锁
                if (file.name !in redLineTests && file.extension in setOf("kt", "java")) {
                    bannedTokens.firstOrNull { text.contains(it) }
                        ?.let { problems += "${file.name} 引用了被禁 SDK：$it" }
                }
                if (file.name !in redLineTests &&
                    file.extension in urlExtensions &&
                    urlLiteral.containsMatchIn(text)
                ) {
                    problems += "${file.name} 含 http(s) URL 字面量（单机项目不允许任何网络地址）"
                }
            }

        // ---------- 3. 依赖白名单（工程方案 1.5 承诺的 CI diff） ----------
        val allowedCoordinatePrefixes = listOf(
            "androidx.", "org.jetbrains.kotlinx:", "junit:",
            "com.google.truth:", "org.robolectric:",
        )
        val modulePattern = Regex("module\\s*=\\s*\"([^\"]+)\"")
        val implementationPattern = Regex(
            "(?:implementation|api|testImplementation|debugImplementation|androidTestImplementation|compileOnly)" +
                "\\s*\\(\\s*\"([^\"]+)\""
        )
        listOf(versionCatalog.asFile, appScript.asFile, rootScript.asFile, settingsScript.asFile)
            .filter { it.exists() }
            .forEach { file ->
                val text = file.readText()
                val coordinates = buildList {
                    addAll(modulePattern.findAll(text).map { it.groupValues[1] })
                    addAll(implementationPattern.findAll(text).map { it.groupValues[1] })
                }.filter { it.contains(":") }   // 跳过 libs.xxx / platform(...) 引用
                coordinates.forEach { coordinate ->
                    if (allowedCoordinatePrefixes.none { coordinate.startsWith(it) }) {
                        problems += "${file.name} 引入了白名单之外的依赖：$coordinate"
                    }
                }
            }

        check(problems.isEmpty()) {
            "红线校验未通过：\n" + problems.joinToString("\n") { "  - $it" }
        }
        logger.lifecycle(
            "✔ verifyOffline 通过：Manifest 零联网权限 / 依赖白名单 / 零被禁 SDK / 零 URL 字面量"
        )
    }
}

tasks.named("preBuild") { dependsOn(verifyOffline) }
tasks.matching { it.name == "check" }.configureEach { dependsOn(verifyOffline) }

// ============================================================
// release 签名材料门禁
// v1.0 的 assembleRelease 完全没有 signingConfig，产出 app-release-unsigned.apk，
// 装不上也上不了架。现在宁可让构建明确失败，也不再悄悄产出一个废包。
// ============================================================
val assertReleaseSigning by tasks.registering {
    group = "verification"
    description = "release 构建前校验签名材料齐全，拒绝产出 unsigned APK"
    doLast {
        check(hasReleaseSigning) {
            """
            release 签名未配置，拒绝产出无法安装的 unsigned APK。
            二选一：
              1) 复制 keystore.properties.example 为 keystore.properties 并填写（该文件已 gitignore）；
              2) 设置环境变量 FORTRESSLIFE_KEYSTORE / FORTRESSLIFE_KEYSTORE_PASSWORD /
                 FORTRESSLIFE_KEY_ALIAS / FORTRESSLIFE_KEY_PASSWORD。
            生成密钥：
              keytool -genkeypair -v -keystore fortresslife.jks -keyalg RSA -keysize 2048 -validity 10000 -alias fortresslife
            """.trimIndent()
        }
    }
}

tasks.matching { it.name.startsWith("assembleRelease") || it.name.startsWith("bundleRelease") }
    .configureEach { dependsOn(assertReleaseSigning) }
