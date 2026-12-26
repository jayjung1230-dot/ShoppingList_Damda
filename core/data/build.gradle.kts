plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.damda.core.data"
    compileSdk = 36

    defaultConfig {
        minSdk = 30
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    api(projects.core.model)
    implementation(projects.core.currency)
    implementation(projects.core.database)
    implementation(projects.core.datastore)
    implementation(projects.core.parser)
    implementation(libs.kotlinx.coroutines.core)
}
