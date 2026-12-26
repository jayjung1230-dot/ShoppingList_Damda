plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.damda.feature.sync"
    compileSdk = 36

    defaultConfig { minSdk = 30 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(projects.core.currency)
    implementation(projects.core.data)
    implementation(projects.core.notification)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)
}
