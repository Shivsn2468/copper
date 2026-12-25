plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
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
    implementation(project(":core:database"))
    // The feature's icon in Settings.
    implementation(project(":core:designsystem"))
    implementation(project(":core:feature"))
    implementation(project(":core:settings"))

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    testImplementation(libs.junit)
}

// The reader's test uses the masked samples in the repository's samples folder (never samples/raw).
val sampleFile = rootProject.file("samples/notifications.txt")
val samplesDir = rootProject.file("samples").absolutePath
tasks.withType<Test>().configureEach {
    inputs.file(sampleFile).withPropertyName("samples")
    systemProperty("copper.samples", samplesDir)
}
