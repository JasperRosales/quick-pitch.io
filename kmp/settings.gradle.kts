rootProject.name = "QuickPitch"

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        // The Android speech engine and its model are only published as files on GitHub.
        // gradle/verification-metadata.xml has the hash that each of them must match.
        fun speech(group: String, path: String) = exclusiveContent {
            forRepository {
                ivy("https://github.com/k2-fsa/sherpa-onnx/releases/download") {
                    patternLayout { artifact(path) }
                    metadataSources { artifact() }
                }
            }
            filter { includeGroup(group) }
        }
        speech("k2-fsa", "v[revision]/[module]-[revision].[ext]")
        speech("k2-fsa.models", "asr-models/[module]-[revision].[ext]")
    }
}

include(":core", ":app", ":androidApp")
