plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.copper.tracker"
    compileSdk {
        version = release(libs.versions.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        applicationId = "com.copper.tracker"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 1
        versionName = "0.0.1"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
    buildTypes {
        // "Copper Test": a second app next to the real one, with its own key and its own empty database, to
        // try a restore on a freshly installed app. It also holds a made-up data filler (src/trial).
        create("trial") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".trial"
            matchingFallbacks += "debug"
        }
    }
    // The daily job's tests start a real WorkManager on the laptop.
    testOptions.unitTests.isIncludeAndroidResources = true
}

dependencies {
    implementation(project(":core:database"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:feature"))
    implementation(project(":core:security"))
    implementation(project(":core:settings"))
    implementation(project(":capture:sms"))
    implementation(project(":capture:notifications"))
    implementation(project(":feature:home"))
    implementation(project(":feature:transactions"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:widget"))
    implementation(project(":feature:sorting"))
    implementation(project(":feature:insights"))
    implementation(project(":feature:budgets"))
    implementation(project(":feature:bills"))
    implementation(project(":feature:lending"))
    implementation(project(":feature:search"))
    implementation(project(":feature:backup"))
    implementation(project(":feature:statements"))

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.work.runtime)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.work.testing)
    testImplementation(libs.androidx.datastore.preferences)
    testImplementation(libs.kotlinx.coroutines.test)
}
