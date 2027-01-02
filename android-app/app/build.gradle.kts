plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.google.services)
}

fun propOrEnv(name: String): String {
    val prop = (project.findProperty(name) as String?)?.trim().orEmpty()
    if (prop.isNotEmpty()) return prop
    return System.getenv(name)?.trim().orEmpty()
}

fun escapeBuildConfig(value: String): String =
    value.replace("\\", "\\\\").replace("\"", "\\\"")

val feedUrl = propOrEnv("JOBDEDO_FEED_URL")
    .ifBlank { "https://jobdedo-android-feed.albertgomez601.workers.dev/v1/android-feed" }
val fallbackFeedUrl = propOrEnv("JOBDEDO_FEED_FALLBACK_URL")
    .ifBlank { "https://thezomibiefapper.github.io/JobDedo/android-feed.json" }

val releaseKeystoreFile = propOrEnv("JOBDEDO_KEYSTORE_FILE")
val releaseKeystorePassword = propOrEnv("JOBDEDO_KEYSTORE_PASSWORD")
val releaseKeyAlias = propOrEnv("JOBDEDO_KEY_ALIAS")
val releaseKeyPassword = propOrEnv("JOBDEDO_KEY_PASSWORD")
val hasReleaseSigning = releaseKeystoreFile.isNotBlank() &&
    releaseKeystorePassword.isNotBlank() &&
    releaseKeyAlias.isNotBlank() &&
    releaseKeyPassword.isNotBlank()

android {
    namespace = "com.example"
    compileSdk = 36

    defaultConfig {
        applicationId = "in.jobdedo.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 6
        versionName = "1.1.4"

        buildConfigField("String", "FEED_URL", "\"${escapeBuildConfig(feedUrl)}\"")
        buildConfigField("String", "FEED_FALLBACK_URL", "\"${escapeBuildConfig(fallbackFeedUrl)}\"")
    }

    signingConfigs {
        create("release") {
            if (hasReleaseSigning) {
                storeFile = file(releaseKeystoreFile)
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            // R8 code shrinking + obfuscation produce mapping.txt for Play Console deobfuscation.
            isMinifyEnabled = true
            isShrinkResources = true
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Include native debug symbols in a separate Play Console upload when any dependency
            // ships them. The bundled AndroidX .so files are pre-stripped, so AGP omits the zip.
            ndk {
                debugSymbolLevel = "FULL"
            }
        }
        debug {
            // Uses Android's default debug signing (~/.android/debug.keystore); never commit a keystore.
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

val verifyReleaseConfig = tasks.register("verifyReleaseConfig") {
    doLast {
        val problems = mutableListOf<String>()
        if (feedUrl.isNotBlank() && (
                !feedUrl.startsWith("https://") ||
                    feedUrl.contains("REPLACE_ME", ignoreCase = true) ||
                    feedUrl.contains("YOUR_WORKER", ignoreCase = true)
                )
        ) {
            problems += "JOBDEDO_FEED_URL must be empty (standalone direct-on-device mode) or a real https:// feed URL (got '$feedUrl')"
        }
        if (!fallbackFeedUrl.startsWith("https://") ||
            fallbackFeedUrl.contains("REPLACE_ME", ignoreCase = true) ||
            fallbackFeedUrl.contains("YOUR_WORKER", ignoreCase = true)
        ) {
            problems += "JOBDEDO_FEED_FALLBACK_URL must be a real https:// fallback URL (got '$fallbackFeedUrl')"
        }
        if (!hasReleaseSigning) {
            problems += "Release signing requires JOBDEDO_KEYSTORE_FILE, JOBDEDO_KEYSTORE_PASSWORD, JOBDEDO_KEY_ALIAS, and JOBDEDO_KEY_PASSWORD (debug keystore is forbidden for Play releases)"
        } else if (!file(releaseKeystoreFile).isFile) {
            problems += "Release keystore file does not exist: $releaseKeystoreFile"
        }
        if (problems.isNotEmpty()) {
            throw GradleException("Release build guard failed:\n - " + problems.joinToString("\n - "))
        }
    }
}

tasks.matching { task ->
    task.name == "preReleaseBuild" ||
        task.name == "bundleRelease" ||
        task.name == "assembleRelease" ||
        task.name == "validateSigningRelease"
}.configureEach {
    dependsOn(verifyReleaseConfig)
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.auth)
    implementation(libs.firebase.ai)
    implementation(libs.firebase.appcheck.playintegrity)
    debugImplementation(libs.firebase.appcheck.debug)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.googleid)

    testImplementation(libs.junit)
}
