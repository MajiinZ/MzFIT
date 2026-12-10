import java.util.Properties
import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}
kotlin {
    androidTarget()
    jvm("desktop")
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser()
        binaries.executable()
    }
    if (System.getProperty("os.name").startsWith("Mac")) {
        listOf(iosArm64(), iosSimulatorArm64()).forEach {
            it.binaries.framework { baseName = "TrainingApp"; isStatic = true }
        }
    }
    jvmToolchain(21)
    sourceSets {
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(project(":shared"))
            implementation(project(":di"))
            implementation(project(":navigation"))
            implementation(project(":feature:training"))
        }
        androidMain.dependencies {
            implementation(libs.zxing.core)
            implementation(libs.activity.compose)
            implementation("androidx.core:core-splashscreen:1.0.1")
            implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
            implementation("androidx.camera:camera-camera2:1.4.2")
            implementation("androidx.camera:camera-lifecycle:1.4.2")
            implementation("androidx.camera:camera-view:1.4.2")
            implementation("com.google.mlkit:pose-detection:18.0.0-beta5")
        }
        val androidInstrumentedTest by getting
        androidInstrumentedTest.dependencies {
            implementation("androidx.test:runner:1.6.2")
            implementation("androidx.test.ext:junit:1.2.1")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.1")
        }
        val desktopMain by getting
        desktopMain.dependencies {
            implementation(libs.zxing.core)
            implementation(compose.desktop.currentOs)
            implementation(libs.coroutines.swing)
            implementation("org.json:json:20240303")
        }
    }
}
val releaseKeys = Properties().apply {
    val source = rootProject.file("signing.properties")
    if (source.exists()) source.inputStream().use { load(it) }
}
val signingFields = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
val hasReleaseKeys = signingFields.all { !releaseKeys.getProperty(it).isNullOrBlank() }

android {
    namespace = "com.mlpt.app"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.mlpt.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 15
        versionName = "0.9.4"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    sourceSets.named("debug") {
        manifest.srcFile("src/androidDebug/AndroidManifest.xml")
        res.srcDir("src/androidDebug/res")
    }
    signingConfigs {
        if (hasReleaseKeys) create("upload") {
            storeFile = rootProject.file(releaseKeys.getProperty("storeFile"))
            storePassword = releaseKeys.getProperty("storePassword")
            keyAlias = releaseKeys.getProperty("keyAlias")
            keyPassword = releaseKeys.getProperty("keyPassword")
        }
    }
    buildTypes {
        getByName("release") {
            isDebuggable = false
            if (hasReleaseKeys) signingConfig = signingConfigs.getByName("upload")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}
compose.desktop {
    application {
        mainClass = "com.mlpt.app.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Dmg, TargetFormat.Deb)
            if (System.getProperty("os.name").startsWith("Windows")) modules("jdk.crypto.mscapi")
            packageName = "MzFit"
            packageVersion = "1.0.0"
            windows { iconFile.set(rootProject.file("branding/mzfit-desktop.ico")) }
            macOS { iconFile.set(rootProject.file("branding/mzfit-desktop.icns")) }
            linux { iconFile.set(rootProject.file("branding/mzfit-store-icon-512.png")) }
        }
    }
}

// An unsigned bundle must never be mistaken for an upload-ready release.
tasks.register("verifyReleaseSigning") {
    doLast {
        check(hasReleaseKeys) { "Release signing is missing. Copy signing.properties.example to signing.properties and configure an upload key." }
        check(rootProject.file(releaseKeys.getProperty("storeFile")).isFile) { "Upload keystore file is missing." }
    }
}
tasks.matching { it.name == "preReleaseBuild" }.configureEach { dependsOn("verifyReleaseSigning") }
