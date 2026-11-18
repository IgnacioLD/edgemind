pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

// Foojay resolver lets Gradle auto-download a JDK 21 (matching `kotlin { jvmToolchain(21) }` in
// :app) when one isn't already installed. Without this, fresh checkouts on machines that only
// have JDK 25 (or whatever) would fail with "No matching toolchains found".
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "0.8.0"
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // sherpa-onnx ships its Android AAR only as a GitHub release asset.
        ivy("https://github.com/k2-fsa/sherpa-onnx/releases/download") {
            patternLayout { artifact("v[revision]/[module]-[revision].[ext]") }
            metadataSources { artifact() }
            content { includeGroup("k2-fsa") }
        }
    }
}

rootProject.name = "Vela"
include(":app")
