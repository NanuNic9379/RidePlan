plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.roborazzi)
}

dependencies {
    implementation(projects.shared)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.splashscreen)
    // Launcher widget (#643): Compose-style code that renders RemoteViews; used only in androidApp.
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.compose.foundation)
    // The set-up screen of the launcher widget (#643) uses the same Material components as the app.
    implementation(libs.compose.material3)
    implementation(libs.maplibre.compose)
    implementation(libs.valhalla.mobile)
    implementation(libs.valhalla.models.config)
    // Nostr (#3): native Schnorr check (about 1.4 MB per processor) and relay websockets.
    implementation(libs.secp256k1.jni.android)
    implementation(libs.okhttp)
    // Offline voice commands (#227): Vosk (about 10 MB per processor, stored uncompressed). Its JNA
    // dependency must be the Android AAR, which carries libjnidispatch.so, not the desktop jar.
    implementation(libs.vosk.android) { exclude(group = "net.java.dev.jna") }
    implementation(libs.jna) { artifact { type = "aar" } }
    runtimeOnly(libs.maplibre.compose.runtime.vulkan.android)
}

/**
 * Version number = number of commits on main. It grows with every merge, so
 * Release vN+1 is always "newer" than vN (needed by the update, #30).
 * Without git (e.g. sources from a zip) it starts from 1.
 */
val commitCount: Int = providers.environmentVariable("RIDEPLAN_VERSION_CODE").orNull?.toIntOrNull()
    // An explicit number (F-Droid, reproducible-build check #185) makes the build independent of git history.
    ?: runCatching {
        providers.exec { commandLine("git", "rev-list", "--count", "HEAD") }
            .standardOutput.asText.get().trim().toInt()
    }.getOrDefault(1)

/**
 * Official Releases (pipeline, #46) start from 100 upwards: so they are always "newer"
 * than any test APK built on a work branch, which only has [commitCount]
 * (branches have more commits than main, where each PR becomes a single commit).
 */
val officialOffset: Int = if (providers.environmentVariable("RIDEPLAN_OFFICIAL_RELEASE").orNull == "true") 100 else 0
val appVersionCode: Int = commitCount + officialOffset

/** Major.minor of versionName ("0.2"): one source of truth, gradle.properties, also read by release.yml (#831). */
val appVersionMajorMinor: String = providers.gradleProperty("rideplan.versionMajorMinor").get().also {
    require(Regex("""\d+\.\d+""").matches(it)) { "rideplan.versionMajorMinor must look like 0.2, not '$it'" }
}

/**
 * Patch of versionName ("0.3.<patch>"): versionCode minus `rideplan.versionPatchBase` (#872), so it restarts at 0
 * with every minor. Never below 0 (a branch build has fewer commits than the base). versionCode itself is
 * untouched: the updater and What's New compare it, so it only ever grows.
 */
val appVersionPatch: Int = (appVersionCode - providers.gradleProperty("rideplan.versionPatchBase").get().toInt()).coerceAtLeast(0)

/**
 * Release signing key: it comes only from environment variables (pipeline secrets).
 * Never in the repo. Without it, the release is signed with the debug key and does not update from the Releases.
 */
val releaseKeystore: String? = System.getenv("RIDEPLAN_KEYSTORE_FILE")?.takeIf { file(it).exists() }

/**
 * The official release (release.yml sets RIDEPLAN_OFFICIAL_RELEASE=true) must never fall back to the
 * debug key: a release built without its signing key fails instead of shipping a wrongly signed APK.
 * Local and CI builds without the flag keep working with the debug key.
 */
val officialRelease: Boolean = providers.environmentVariable("RIDEPLAN_OFFICIAL_RELEASE").orNull == "true"

android {
    namespace = "io.github.nanunic9379.rideplan"
    // Compose 1.13 needs compileSdk 37.1+, maplibre-compose 0.21 needs 37.2+ (AAR metadata check).
    compileSdk {
        version = release(libs.versions.android.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        applicationId = "io.github.nanunic9379.rideplan"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = appVersionCode
        versionName = "$appVersionMajorMinor.$appVersionPatch"
        // Road data for route calculation (#3), "routing-data" Release from routing-data.yml
        buildConfigField("String", "ROUTING_DATA_URL", "\"https://github.com/NanuNic9379/RidePlan/releases/download/routing-data/\"")
        buildConfigField("String", "VALHALLA_VERSION", "\"${libs.versions.valhalla.engine.get()}\"")
        // Areas of road data (#14): index in "routing-index", each area in its own Release.
        buildConfigField("String", "ROUTING_RELEASES_URL", "\"https://github.com/NanuNic9379/RidePlan/releases/download/\"")
    }

    buildFeatures { buildConfig = true }

    // Screenshot tests (#188): Robolectric native graphics, with the merged resources and manifest.
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("RIDEPLAN_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("RIDEPLAN_KEY_ALIAS")
                keyPassword = System.getenv("RIDEPLAN_KEY_PASSWORD")
                // v2 and v3 (#390): v3 carries the key-rotation lineage, so the key can be replaced later
                // without breaking updates. v1 is not needed: minSdk is above 24.
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            val release = signingConfigs.findByName("release")
            if (release == null && officialRelease) {
                throw GradleException(
                    "RIDEPLAN_OFFICIAL_RELEASE=true but no release signing key (RIDEPLAN_KEYSTORE_FILE missing or not a file): refusing to sign with the debug key.",
                )
            }
            signingConfig = release ?: signingConfigs.getByName("debug")
        }
    }

    /**
     * github: Release APKs, with in-app update (#30).
     * fdroid: no in-app update and no permission to install apps (F-Droid does that).
     */
    flavorDimensions += "distribution"
    productFlavors {
        create("github") {
            dimension = "distribution"
            buildConfigField("String", "UPDATE_REPO", "\"NanuNic9379/RidePlan\"")
        }
        create("fdroid") {
            dimension = "distribution"
        }
    }

    /** One APK per processor: smaller to download. */
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

dependencies {
    // WorkManager: the update check (GitHub flavor only) and the daily check of followed rides (#160).
    implementation(libs.androidx.work.runtime)
}

roborazzi {
    outputDir.set(file("src/test/screenshots"))
}

dependencies {
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.compose.material3)
    testImplementation(libs.robolectric)
    testImplementation(libs.compose.ui.test.junit4)
    // Registers the ComponentActivity that createComposeRule launches; test classpath only.
    testImplementation(libs.compose.ui.test.manifest)
}
