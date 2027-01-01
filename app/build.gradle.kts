plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val appVersion = rootProject.file("VERSION").readText().trim()
val versionParts = appVersion.split(".").map { it.toIntOrNull() ?: error("VERSION must use MAJOR.MINOR.PATCH.") }
require(versionParts.size == 3) { "VERSION must use MAJOR.MINOR.PATCH." }
require(versionParts.all { it >= 0 } && versionParts[1] < 1000 && versionParts[2] < 1000) {
    "VERSION must contain non-negative numbers and MINOR/PATCH values below 1000."
}
val appVersionCode = versionParts[0].toLong() * 1_000_000L +
    versionParts[1].toLong() * 1_000L +
    versionParts[2].toLong()
require(appVersionCode <= Int.MAX_VALUE) { "VERSION is too large for Android versionCode." }

android {
    buildFeatures {
        buildConfig = true
    }

    namespace = "com.mobinsharifi.arazo"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.mobinsharifi.arazo"
        minSdk = 29
        targetSdk = 35
        versionCode = appVersionCode.toInt()
        versionName = appVersion
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        testInstrumentationRunnerArguments["clearPackageData"] = "true"
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        execution = "ANDROIDX_TEST_ORCHESTRATOR"
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.fromTarget("17")
    }
}

dependencies {
    implementation("androidx.core:core:1.20.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20261213")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:core:1.6.1")
    androidTestUtil("androidx.test:orchestrator:1.6.1")
}
