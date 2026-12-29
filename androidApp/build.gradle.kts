import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_11
    }
}
dependencies {
    constraints {
        implementation(libs.guava) {
            because("Fix CVE-2026-102554 in transitive Guava dependencies")
        }
    }

    implementation(project(":shared"))

    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.google.mobileAds)
    implementation(libs.google.ump)

    implementation(libs.compose.uiToolingPreview)
    debugImplementation(libs.compose.uiTooling)
    testImplementation(libs.junit)
}

val configuredAdMobAppId = providers.gradleProperty("justShootAdMobAppId")
val sampleAdMobAppId = "ca-app-pub-3940256099942544~3347511713"

android {
    signingConfigs {
        create("releaseSigning") {
            storeFile = providers.gradleProperty("justShootReleaseStoreFile").orNull?.let { file(it) }
            keyAlias = "justshootcamera"
            storePassword = providers.gradleProperty("justShootReleaseStorePassword").orNull
            keyPassword = providers.gradleProperty("justShootReleaseKeyPassword").orNull
        }
    }
    namespace = "dev.alexmdev.justshootcamera"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        manifestPlaceholders["adMobAppId"] = configuredAdMobAppId.orElse(sampleAdMobAppId).get()
        buildConfigField("boolean", "ADS_ENABLED", configuredAdMobAppId.isPresent.toString())
        applicationId = "dev.alexmdev.justshootcamera"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 2
        versionName = "1.0.1"
        buildConfigField("String", "UMP_TEST_DEVICE_ID", "\"\"")
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    buildTypes {
        debug {
            val umpTestDeviceId = providers.gradleProperty("umpTestDeviceId").orElse("").get()
            require(umpTestDeviceId.matches(Regex("(?:[A-Fa-f0-9]{32}|emulator)?"))) {
                "umpTestDeviceId must be a UMP test device hash or emulator."
            }
            buildConfigField("String", "UMP_TEST_DEVICE_ID", "\"$umpTestDeviceId\"")
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("releaseSigning")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        buildConfig = true
        compose = true
    }
}
