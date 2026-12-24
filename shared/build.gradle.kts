import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}

kotlin {
    listOf(iosArm64(), iosSimulatorArm64()).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "Shared"
            isStatic = true
        }
    }

    androidLibrary {
        namespace = "io.github.nanunic9379.rideplan.shared"
        // Compose 1.13 needs compileSdk 37.1+ (AAR metadata check), same level as androidApp.
        compileSdk {
            version = release(libs.versions.android.compileSdk.get().toInt()) {
                minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
            }
        }
        minSdk = libs.versions.android.minSdk.get().toInt()
        compilerOptions { jvmTarget = JvmTarget.JVM_17 }
        androidResources { enable = true }
        withHostTest {}
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)
            implementation(libs.maplibre.compose)
            implementation(libs.qrose)
            implementation(libs.kotlinx.serialization.json)
            // Nostr signature check (#3). The native part comes from the app (jni-android) or,
            // in host tests, from jni-jvm below.
            implementation(libs.secp256k1.kmp)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
        getByName("androidHostTest").dependencies {
            implementation(libs.secp256k1.jni.jvm)
        }
    }
}

// Validation bench of the lean analysis (#296 A6), see docs/handbook/lean-validation.md: the fixtures
// folder is an input of the host tests, and the -PleanFixtures.* properties reach the test JVM.
tasks.withType<Test>().configureEach {
    val fixtures = layout.projectDirectory.dir("src/androidHostTest/fixtures/lean")
    inputs.files(fileTree(fixtures)).withPropertyName("leanFixtures")
    // The real area outlines read by CrossAreaRealOutlinesTest (#663).
    inputs.files(rootProject.layout.projectDirectory.file("data/routing-areas.json"), fileTree(rootProject.layout.projectDirectory.dir("data/outlines")))
        .withPropertyName("areaData")
    systemProperty("rideplan.leanFixtures", fixtures.asFile.absolutePath)
    // The official version code of a build from here (commit count + 100, as release.yml), read by
    // WhatsNewCodesTest to check that no What's New code is above the build that ships it (#874).
    // Absent without git history, then that check is skipped.
    runCatching {
        providers.exec { commandLine("git", "rev-list", "--count", "HEAD") }
            .standardOutput.asText.get().trim().toInt()
    }.getOrNull()?.let { systemProperty("rideplan.officialVersionCode", it + 100) }
    for (key in listOf("regenerate", "import", "name", "synthetic")) {
        providers.gradleProperty("leanFixtures.$key").orNull?.let { systemProperty("rideplan.leanFixtures.$key", it) }
    }
}

compose.resources {
    packageOfResClass = "io.github.nanunic9379.rideplan.resources"
}
