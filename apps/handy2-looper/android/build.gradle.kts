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

android {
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
        versionCode = 3
        versionName = "1.2.0-beta.1"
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
