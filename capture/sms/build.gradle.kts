plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.copper.capture.sms"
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
    buildFeatures {
        // The "Unrecognised messages" screen.
        compose = true
    }
}

dependencies {
    api(project(":core:model"))
    implementation(project(":core:database"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:feature"))
    implementation(project(":core:settings"))

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    debugImplementation(libs.compose.ui.tooling)

    testImplementation(libs.junit)
}

// The parser tests read the masked samples in the repository's samples folder (never samples/raw).
val sampleFiles = listOf("kotak.txt", "jupiter.txt").map { rootProject.file("samples/$it") }
val samplesDir = rootProject.file("samples").absolutePath
tasks.withType<Test>().configureEach {
    inputs.files(sampleFiles).withPropertyName("samples")
    systemProperty("copper.samples", samplesDir)
}
