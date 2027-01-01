plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "dk.arnested.shelters.car"
}

kotlin {
    compilerOptions {
        allWarningsAsErrors = true
    }
}

dependencies {
    implementation(project(":core"))
    implementation(libs.androidx.core)
    implementation(libs.androidx.lifecycle)
    implementation(libs.car.app)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.car.app.testing)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.robolectric)
}
