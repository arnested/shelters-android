plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "dk.arnested.shelters"

    defaultConfig {
        // Google Play needs different numbers for phones and cars. The number for cars ends with 1.
        versionCode = providers.gradleProperty("versionCode").getOrElse("1").toInt() * 10 + 1
    }
}

dependencies {
    implementation(project(":car"))
    implementation(project(":core"))
    implementation(libs.car.app.automotive)
}
