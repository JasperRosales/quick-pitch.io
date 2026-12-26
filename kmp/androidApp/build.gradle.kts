import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

/** Android's packager unpacks assets ending in .gz, so the speech model travels under a neutral name. */
abstract class BundleSpeechModel : DefaultTask() {
    @get:InputFile abstract val model: RegularFileProperty
    @get:OutputDirectory abstract val output: DirectoryProperty

    @TaskAction
    fun copy() {
        model.get().asFile.copyTo(output.get().file("speech-model.bin").asFile, overwrite = true)
    }
}

val bundleSpeechModel = tasks.register<BundleSpeechModel>("bundleSpeechModel") {
    model.set(rootDir.resolve("../public/model.tar.gz"))
}

android {
    namespace = "io.quickpitch.android"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        applicationId = "io.quickpitch"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0.0"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Lets a release build be installed for testing. Replace with your own key before publishing.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    androidResources { noCompress += "bin" }
}

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_11) } }

androidComponents.onVariants { variant ->
    variant.sources.assets?.addGeneratedSourceDirectory(bundleSpeechModel, BundleSpeechModel::output)
}

dependencies {
    implementation(project(":app"))
    implementation(libs.activity.compose)
    implementation(libs.compose.foundation)
    implementation(libs.coroutines.android)
}
