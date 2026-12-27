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

val sideBySide = providers.gradleProperty("looperPreview").isPresent
if (sideBySide) layout.buildDirectory.set(file("build/preview"))
android {
    sourceSets.named("main") { assets.srcDir("../controller") }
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
        versionCode = 6
        versionName = "1.3.0-beta.1"
        manifestPlaceholders["controllerLabel"] = if (sideBySide) "Looper Preview" else "Handy2 Looper"
        manifestPlaceholders["controllerIcon"] = if (sideBySide) "@drawable/preview" else "@mipmap/ic_launcher"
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
    sourceSets.named("test") { kotlin.srcDir("tests/kotlin") }
}

tasks.named("preBuild") { dependsOn(bundleManual) }

dependencies { testImplementation("junit:junit:4.13.2") }
