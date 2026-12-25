plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.copper.capture.notifications"
    compileSdk {
        version = release(libs.versions.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    api(project(":core:model"))
    // The feature's icon in Settings.
    implementation(project(":core:designsystem"))
    implementation(project(":core:feature"))

    testImplementation(libs.junit)
}
