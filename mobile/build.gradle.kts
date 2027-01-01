plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "dk.arnested.shelters"

    defaultConfig {
        // Google Play needs different numbers for phones and cars. The number for phones ends with 0.
        versionCode = providers.gradleProperty("versionCode").getOrElse("1").toInt() * 10
    }

    buildFeatures {
        compose = true
    }
}

kotlin {
    compilerOptions {
        allWarningsAsErrors = true
    }
}

dependencies {
    implementation(project(":car"))
    implementation(project(":core"))
    implementation(libs.activity.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.core)
    implementation(libs.androidx.lifecycle.compose)
    implementation(libs.car.app.projected)
    implementation(libs.compose.material3)
    implementation(libs.maplibre)
    debugImplementation(libs.compose.ui.test.manifest)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.robolectric)
}
