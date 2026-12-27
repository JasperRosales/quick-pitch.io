@file:OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)

import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose)
}

/** The speech model already lives in the web app's public folder. Bundle that copy instead of a second 40 MB one. */
val speechModel = tasks.register<Copy>("speechModel") {
    from(rootDir.resolve("../public/model.tar.gz")) { rename { "speech-model.tar.gz" } }
    into(layout.buildDirectory.dir("speechModel"))
}

kotlin {
    android {
        namespace = "io.quickpitch.app"
        compileSdk { version = release(37) { minorApiLevel = 2 } }
        minSdk = 24
        androidResources { enable = true }
        compilerOptions { jvmTarget.set(JvmTarget.JVM_11) }
    }
    jvm()
    wasmJs {
        outputModuleName = "quickpitch"
        browser { commonWebpackConfig { outputFileName = "quickpitch.js" } }
        binaries.executable()
    }
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "QuickPitchKit"
            isStatic = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":core"))
            implementation(libs.compose.foundation)
            implementation(libs.compose.resources)
            implementation(libs.lifecycle.compose)
        }
        androidMain.dependencies {
            implementation(libs.activity.compose)
            implementation(libs.coroutines.android)
            implementation(libs.vosk.android)
            implementation("${libs.jna.get()}@aar")
        }
        jvmMain {
            resources.srcDir(speechModel)
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(libs.coroutines.swing)
                implementation(libs.vosk.jvm)
            }
        }
        jvmTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.compose.ui.test)
        }
        iosTest.dependencies { implementation(kotlin("test")) }
        wasmJsMain {
            resources.srcDir(speechModel)
            dependencies { npm("vosk-browser", "0.0.8") }
        }
    }
}

compose.resources {
    packageOfResClass = "io.quickpitch.app.res"
}

compose.desktop.application {
    mainClass = "io.quickpitch.app.MainKt"
    nativeDistributions {
        targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
        packageName = "Quick Pitch"
        packageVersion = "1.0.0"
        modules("java.net.http", "jdk.unsupported")
    }
    // Vosk and JNA look classes up by name.
    buildTypes.release.proguard { isEnabled = false }
}
