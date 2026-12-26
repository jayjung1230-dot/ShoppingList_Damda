plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.damda.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.damda.app"
        minSdk = 30
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // Directly installable sideload signing; replace with Play Store keystore for store launch
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(projects.core.model)
    implementation(projects.core.analytics)
    implementation(projects.core.database)
    implementation(projects.core.datastore)
    implementation(projects.core.parser)
    implementation(projects.core.data)
    implementation(projects.core.notification)
    implementation(projects.core.ui)

    implementation(projects.feature.share)
    implementation(projects.feature.home)
    implementation(projects.feature.detail)
    implementation(projects.feature.sync)
    implementation(projects.feature.report)
    implementation(projects.feature.settings)
    implementation(projects.feature.social)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)
}
