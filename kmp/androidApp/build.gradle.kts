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

// The build server passes both of these in. A local build is version 1.0.0 with the debug key.
val buildNumber = providers.gradleProperty("buildNumber").orNull?.toInt() ?: 0
val releaseKey = providers.environmentVariable("ANDROID_KEYSTORE_FILE").orNull

android {
    namespace = "io.quickpitch.android"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        applicationId = "io.quickpitch"
        minSdk = 24
        targetSdk = 37
        versionCode = maxOf(1, buildNumber)
        versionName = "1.0.$buildNumber"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
    }
    // The same app twice: the APK on GitHub updates itself, and the one for Google Play leaves that to Google.
    flavorDimensions += "store"
    productFlavors {
        create("direct") { dimension = "store" }
        create("play") { dimension = "store" }
    }
    signingConfigs {
        if (releaseKey != null) create("release") {
            storeFile = file(releaseKey)
            storePassword = providers.environmentVariable("ANDROID_KEYSTORE_PASSWORD").orNull
            keyAlias = "quickpitch"
            keyPassword = storePassword
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Without the release key, the debug key still gives you an APK you can install for testing.
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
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
    implementation(libs.splashscreen)
    implementation(libs.compose.foundation)
    implementation(libs.coroutines.android)
}
