import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

/** The speech model, unpacked where Android's packager expects assets. */
abstract class BundleSpeechModel @Inject constructor(private val files: FileSystemOperations, private val archives: ArchiveOperations) : DefaultTask() {
    @get:InputFiles abstract val model: ConfigurableFileCollection
    @get:OutputDirectory abstract val output: DirectoryProperty

    @TaskAction
    fun unpack() {
        files.sync {
            from(archives.tarTree(archives.bzip2(model.singleFile))) {
                include("*/*.onnx", "*/tokens.txt")
                eachFile { path = "speech/$name" }
                includeEmptyDirs = false
            }
            into(output)
        }
    }
}

val speechModel = configurations.create("speechModel") { isTransitive = false }

val bundleSpeechModel = tasks.register<BundleSpeechModel>("bundleSpeechModel") { model.from(speechModel) }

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
        manifestPlaceholders["name"] = "Quick Pitch"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
    }
    // The same app three times: the APK on GitHub updates itself, the one for Google Play leaves that to Google, and the
    // beta is an app of its own, so people can try what's next without giving up the version they have.
    flavorDimensions += "store"
    productFlavors {
        create("direct") { dimension = "store" }
        create("play") { dimension = "store" }
        create("beta") {
            dimension = "store"
            applicationIdSuffix = ".beta"
            versionName = "1.1-beta.$buildNumber"
            manifestPlaceholders["name"] = "Quick Pitch Beta"
        }
    }
    sourceSets.getByName("beta") {
        manifest.srcFile("src/direct/AndroidManifest.xml")
        kotlin.directories.add("src/direct/kotlin")
        res.directories.add("src/direct/res")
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
    // Squeezes the speech engine as well, which takes a good 40 MB off the download.
    packaging.jniLibs.useLegacyPackaging = true
}

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_11) } }

androidComponents.onVariants { variant ->
    variant.sources.assets?.addGeneratedSourceDirectory(bundleSpeechModel, BundleSpeechModel::output)
}

dependencies {
    speechModel("${libs.speech.model.get()}@tar.bz2")
    implementation(project(":app"))
    implementation(libs.activity.compose)
    implementation(libs.splashscreen)
    implementation(libs.compose.foundation)
    implementation(libs.coroutines.android)
}
