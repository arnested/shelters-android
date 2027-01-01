plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "dk.arnested.shelters.core"
}

kotlin {
    compilerOptions {
        allWarningsAsErrors = true
    }
}

dependencies {
    api(project(":data"))
    api(libs.coroutines.android)
    implementation(libs.androidx.core)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.robolectric)
}
