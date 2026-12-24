plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.roborazzi)
}

// 1.2.3 becomes version code 10203. The Release workflow counts on from here by itself.
val appVersion = System.getenv("APP_VERSION") ?: "1.2.2"

val signingKeyFile: String? = System.getenv("SIGNING_KEY_FILE")

android {
    namespace = "com.peachtrainer.app"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.peachtrainer.app"
        minSdk = 26
        targetSdk = 36
        versionName = appVersion
        versionCode = appVersion.split(".").map(String::toInt)
            .let { (major, minor, patch) -> major * 10_000 + minor * 100 + patch }
        // Lets the app open issues. It comes from a repository secret, so APKs that hold it must never be public.
        buildConfigField("String", "GITHUB_KEY", "\"${System.getenv("PEACH_GITHUB_TOKEN").orEmpty().trim()}\"")
    }

    signingConfigs {
        if (signingKeyFile != null) {
            create("release") {
                storeFile = file(signingKeyFile)
                storePassword = System.getenv("SIGNING_KEY_PASSWORD")
                keyAlias = "peach"
                keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions.unitTests.isIncludeAndroidResources = true
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.lifecycle.runtime)
    implementation(libs.core.ktx)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.coroutines.android)
    implementation(libs.serialization.json)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.compose.ui.test)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    debugImplementation(libs.compose.ui.test.manifest)
}
