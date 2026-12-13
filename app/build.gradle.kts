import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.dagger.hilt.android")
    id("com.google.devtools.ksp")
    id("androidx.baselineprofile")
}

// Opt in without changing release's debuggability, R8 or resource shrinking.
val releaseStartupTrace = providers.gradleProperty("lumiStartupTrace")
    .map { it.toBooleanStrict() }
    .orElse(false)

// The optional private checkout supplies the official edition. A public clone builds on its own.
val forceOss = providers.gradleProperty("lumi.oss").map { it.toBooleanStrict() }.orElse(false)
val premiumEdition = !forceOss.get() && file("src/premium/java").isDirectory
// KSP/Hilt outputs must not survive a switch to a source set with fewer declarations.
// Concurrent verification in this checkout needs separate generated resources and classes.
val buildTag = providers.gradleProperty("lumi.buildTag").orNull
require(buildTag == null || buildTag.matches(Regex("[A-Za-z0-9_-]+"))) { "Invalid lumi.buildTag" }
layout.buildDirectory.set(layout.projectDirectory.dir(
    "build/${if (premiumEdition) "official" else "oss"}${buildTag?.let { "/$it" }.orEmpty()}"
))

android {
    namespace = "com.huangder.lumibooks"
    ndkVersion = "28.0.13004108"
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
    compileSdk {
        version = release(37) {
            minorApiLevel = 0
        }
    }

    defaultConfig {
        applicationId = "com.huangder.lumibooks"
        minSdk = 26
        targetSdk = 37
        versionCode = 19
        versionName = "2.4 Beta"

        buildConfigField("boolean", "DIAGNOSTIC_BUILD", "false")
        buildConfigField("boolean", "STARTUP_TRACE_ENABLED", "false")
        buildConfigField("boolean", "PREMIUM_EDITION", premiumEdition.toString())

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
            isUniversalApk = true
        }
    }

    buildTypes {
        release {
            buildConfigField("boolean", "STARTUP_TRACE_ENABLED", releaseStartupTrace.get().toString())
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        create("diagnostic") {
            initWith(getByName("release"))
            versionNameSuffix = "-diagnostic"
            isDebuggable = true
            isMinifyEnabled = false
            isShrinkResources = false
            matchingFallbacks += listOf("release")
            buildConfigField("boolean", "DIAGNOSTIC_BUILD", "true")
            buildConfigField("boolean", "STARTUP_TRACE_ENABLED", "true")
        }
        create("benchmark") {
            initWith(getByName("release"))
            buildConfigField("boolean", "STARTUP_TRACE_ENABLED", "false")
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            isDebuggable = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    sourceSets {
        getByName("main") {
            java.srcDir(if (premiumEdition) "src/premium/java" else "src/oss/java")
            assets.srcDir("../third_party/libmobi/licenses")
            if (premiumEdition) {
                res.srcDir("src/premium/res")
                assets.srcDir("src/premium/assets")
            }
        }
        getByName("debug") {
            if (premiumEdition) {
                java.srcDir("src/premium/debug/java")
                res.srcDir("src/premium/debug/res")
            }
        }
        // Only the debug build type includes the development controls.
        listOf("release", "benchmark", "diagnostic").forEach { buildType ->
            getByName(buildType) {
                java.srcDir("src/nonDebug/java")
                if (premiumEdition) java.srcDir("src/premium/nonDebug/java")
            }
        }
        // The benchmark build measures what release ships, including its Baseline Profile.
        getByName("benchmark") {
            baselineProfiles.srcDir("src/release/generated/baselineProfiles")
        }
        getByName("testDebug") {
            if (premiumEdition) java.srcDir("src/premium/debug/test")
        }
        getByName("test") {
            java.srcDir(if (premiumEdition) "src/premium/test" else "src/oss/test")
        }
    }
    if (premiumEdition) androidResources.noCompress += "tflite"
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            // pdfbox-android 捆绑的 BouncyCastle PQC 参数文件为死资源（全项目无 import），省 ~4MB
            excludes += "org/bouncycastle/**"
        }
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.maxHeapSize = "2g"
                it.systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
                // Optional host JNI build for real Kindle reconstruction tests, never packaged.
                System.getenv("LUMI_KINDLE_NATIVE_DIR")?.let { nativeDirectory ->
                    it.systemProperty("java.library.path", nativeDirectory)
                }
            }
            // 本地单测跑在 JVM 上，解析层里的 android.util.Log 没有实现；
            // 允许框架方法返回默认值，避免 "Method ... not mocked" 直接把用例打挂。
            isReturnDefaultValues = true
        }
    }
}

androidComponents {
    onVariants(selector().withBuildType("debug")) { variant ->
        // Map debug DEX directly from the APK instead of inflating it at process start.
        variant.packaging.dex.useLegacyPackaging.set(false)
    }
    onVariants { variant ->
        if (premiumEdition) variant.sources.manifests.addStaticManifestFile("src/premium/AndroidManifest.xml")
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

// Baseline Profile generation runs against the plugin-created nonMinifiedRelease variant.
// It needs the benchmark receiver that skips onboarding and prepares fixtures; the variant
// is never shipped. The plugin rewrites that build type's source set, so add per variant.
androidComponents {
    onVariants(selector().withBuildType("nonMinifiedRelease")) { variant ->
        variant.sources.java?.addStaticSourceDirectory("src/benchmark/java")
        variant.sources.kotlin?.addStaticSourceDirectory("src/benchmark/java")
        variant.sources.manifests.addStaticManifestFile("src/benchmark/AndroidManifest.xml")
    }
}

dependencies {
    implementation(project(":third_party:subsampling-scale-image-view"))

    // Core Android
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.recyclerview:recyclerview:1.3.2")

    // Compose
    implementation(platform("androidx.compose:compose-bom:2026.06.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.graphics:graphics-shapes:1.0.1")
    // Vendored subset of Fluent UI System Icons containing only vectors used by AppIcons.
    implementation(files("libs/fluentui-system-icons-used.jar"))
    implementation("dev.chrisbanes.haze:haze:1.1.1")
    implementation(project(":third_party:backdrop"))
    implementation("io.github.kyant0:shapes:1.2.0")

    // Navigation
    implementation("androidx.navigation:navigation-compose:2.8.9")

    // Hilt
    implementation("com.google.dagger:hilt-android:2.58")
    ksp("com.google.dagger:hilt-android-compiler:2.58")
    implementation("androidx.hilt:hilt-navigation-compose:1.2.0")

    // Room
    implementation("androidx.room:room-runtime:2.8.4")
    implementation("androidx.room:room-ktx:2.8.4")
    ksp("androidx.room:room-compiler:2.8.4")

    // DataStore
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    // Faithful, sandboxed EPUB HTML/CSS rendering
    implementation("androidx.webkit:webkit:1.16.0")
    implementation("org.jsoup:jsoup:1.22.2")
    implementation(project(path = ":third_party:word-converters", configuration = "shadow"))

    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Linear-time regular expressions for local highlight rules.
    implementation("com.google.re2j:re2j:1.8")

    // PDF text extraction and persistent background conversion
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.hilt:hilt-work:1.2.0")
    ksp("androidx.hilt:hilt-compiler:1.2.0")

    // MinerU Markdown results -> safe local EPUB
    implementation("org.commonmark:commonmark:0.24.0")
    implementation("org.commonmark:commonmark-ext-gfm-tables:0.24.0")
    implementation("org.commonmark:commonmark-ext-gfm-strikethrough:0.24.0")
    implementation("org.commonmark:commonmark-ext-task-list-items:0.24.0")
    implementation("org.commonmark:commonmark-ext-autolink:0.24.0")
    implementation("org.commonmark:commonmark-ext-footnotes:0.24.0")
    implementation("org.commonmark:commonmark-ext-yaml-front-matter:0.24.0")
    implementation("io.noties.markwon:core:4.6.2") {
        exclude(group = "com.atlassian.commonmark")
    }
    implementation("io.noties:prism4j:2.0.0") {
        // Prism4j 2.0.0 still publishes the Java 5 annotations jar, which
        // duplicates the modern annotations artifact already used by AndroidX.
        exclude(group = "org.jetbrains", module = "annotations-java5")
    }
    implementation("ru.noties:jlatexmath-android:0.2.0")
    // Direct dependency: MinerU signed-URL uploads use OkHttp's streaming request body.
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Coil (Image Loading)
    implementation("io.coil-kt:coil:2.7.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-svg:2.7.0")
    if (premiumEdition) implementation("com.google.ai.edge.litert:litert:1.4.2")

    // SVG rasterisation for reader-layout images (coil-svg already pulls this in at runtime;
    // declared explicitly so the reader can rasterise SVG illustrations itself).
    implementation("com.caverock:androidsvg-aar:1.4")

    // Image dominant color extraction
    implementation("androidx.palette:palette-ktx:1.0.0")

    // Testing
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation("org.json:json:20240303")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
    androidTestImplementation("androidx.room:room-testing:2.8.4")
    androidTestImplementation(platform("androidx.compose:compose-bom:2026.06.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    // Installs the bundled Baseline Profile on devices where the store does not.
    implementation("androidx.profileinstaller:profileinstaller:1.4.0")
    baselineProfile(project(":benchmark"))
}

