plugins {
    id("com.android.application") version "8.6.1"
    id("org.jetbrains.kotlin.android") version "2.0.21"
}

val manualAssets = layout.buildDirectory.dir("generated/manual")
val bundleManual by
    tasks.registering(Sync::class) {
        from("docs/user-manual.md")
        into(manualAssets)
    }

// Explicit opt-in only. Normal debug and release builds retain the original app.
// Release scripts read the unqualified version assignments in defaultConfig.
val upgrade = providers.gradleProperty("looperUpgrade").isPresent
val sideBySide = providers.gradleProperty("looperPreview").isPresent
require(!(upgrade && sideBySide)) { "Choose one controller package" }
val preview = upgrade || sideBySide
if (preview) layout.buildDirectory.set(file(if (upgrade) "build/upgrade" else "build/preview"))
android {
    if (preview) {
        sourceSets.named("main") {
            manifest.srcFile("src/preview/AndroidManifest.xml")
            assets.srcDir("src/preview/assets")
            res.srcDir("src/preview/res")
        }
    }
    buildFeatures { buildConfig = true }
    sourceSets.named("main") { assets.srcDir(manualAssets) }
    namespace = "app.handy.phone.direct"
    compileSdk = 35
    buildToolsVersion = "35.0.0"

    defaultConfig {
        // Keep the installed app's identity so signed upgrades retain user recordings.
        applicationId = "app.handy.phone.direct"
        minSdk = 26
        targetSdk = 35
        versionCode = 4
        versionName = "1.2.0-beta.2"
        if (preview) {
            manifestPlaceholders["controllerLabel"] = if (upgrade) "Handy2 Looper" else "Looper Preview"
            manifestPlaceholders["controllerIcon"] = if (upgrade) "@mipmap/ic_launcher" else "@drawable/preview"
        }
        if (upgrade) {
            this.versionCode = 5
            this.versionName = "1.2.0-beta.3-local"
        }
        if (sideBySide) {
            applicationId = "app.handy.looper.preview"
            this.versionCode = 3
            this.versionName = "0.3.0-preview"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    jvmToolchain(17)
    if (preview) sourceSets.named("main") {
        kotlin.srcDir("src/preview/kotlin")
        kotlin.exclude("**/MainActivity.kt")
    }
    sourceSets.named("test") { kotlin.srcDir("tests/kotlin") }
}

tasks.named("preBuild") { dependsOn(bundleManual) }

dependencies { testImplementation("junit:junit:4.13.2") }
