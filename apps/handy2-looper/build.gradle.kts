plugins {
    id("com.android.application") version "8.6.1"
    id("org.jetbrains.kotlin.android") version "2.0.21"
}

android {
    namespace = "app.handy.phone.direct"
    compileSdk = 35
    buildToolsVersion = "35.0.0"

    defaultConfig {
        // Keep the installed app's identity so signed upgrades retain user recordings.
        applicationId = "app.handy.phone.direct"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.1"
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

dependencies { testImplementation("junit:junit:4.13.2") }
