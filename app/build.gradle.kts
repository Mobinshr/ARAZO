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

val releaseKeystorePath = providers.environmentVariable("ARAZO_KEYSTORE_PATH").orNull
val releaseStorePassword = providers.environmentVariable("ARAZO_STORE_PASSWORD").orNull
val releaseKeyAlias = providers.environmentVariable("ARAZO_KEY_ALIAS").orNull
val releaseKeyPassword = providers.environmentVariable("ARAZO_KEY_PASSWORD").orNull
val releaseSigningReady = listOf(
    releaseKeystorePath,
    releaseStorePassword,
    releaseKeyAlias,
    releaseKeyPassword
).all { !it.isNullOrBlank() }

android {
    namespace = "com.mobinsharifi.arazo"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.mobinsharifi.arazo"
        minSdk = 29
        targetSdk = 35
        versionCode = appVersionCode.toInt()
        versionName = appVersion
        testInstrumentationRunner = "android.test.InstrumentationTestRunner"
    }

    signingConfigs {
        if (releaseSigningReady) {
            create("privateRelease") {
                storeFile = file(requireNotNull(releaseKeystorePath))
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = false
            if (releaseSigningReady) {
                signingConfig = signingConfigs.getByName("privateRelease")
            }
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

    kotlinOptions {
        jvmTarget = "17"
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
