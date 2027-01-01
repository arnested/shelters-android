plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "dk.arnested.shelters.car"
    compileSdk = 37

    defaultConfig {
        minSdk = 29
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        warningsAsErrors = true
        // Dependabot reports new versions. A new release must not break the build.
        disable += setOf("AndroidGradlePluginVersion", "GradleDependency", "NewerVersionAvailable")
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

kotlin {
    compilerOptions {
        allWarningsAsErrors = true
    }
}

dependencies {
    implementation(project(":data"))
    implementation(libs.androidx.core)
    implementation(libs.androidx.lifecycle)
    implementation(libs.car.app)
    implementation(libs.coroutines.android)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.car.app.testing)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.robolectric)
}
