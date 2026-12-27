@file:OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)

import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    // Android consumes this same JVM artifact, so everything in jvmMain is shared by Android and desktop.
    jvm {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_11) }
    }
    wasmJs { browser() }
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            api(libs.coroutines.core)
            api(libs.serialization.json)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.coroutines.test)
        }
        jvmMain.dependencies {
            // Same org.vosk API in the desktop jar and the Android aar; each app brings its own binary.
            compileOnly(libs.vosk.jvm)
        }
        jvmTest.dependencies {
            implementation(libs.vosk.jvm)
        }
    }
}

tasks.withType<Test>().configureEach {
    // The model the web app already ships. The KMP apps bundle the same file.
    val model = rootDir.resolve("../public/model.tar.gz")
    inputs.file(model)
    systemProperty("speechModel", model.path)
}
