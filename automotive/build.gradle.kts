plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "dk.arnested.shelters"
    compileSdk = 37

    defaultConfig {
        applicationId = "dk.arnested.shelters"
        minSdk = 29
        targetSdk = 36
        // The release workflow sets the version from the Git tag.
        versionCode = providers.gradleProperty("versionCode").getOrElse("1").toInt()
        versionName = providers.gradleProperty("versionName").getOrElse("dev")
    }

    buildTypes {
        release {
            // A key that every developer has. Google Play does not accept it.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        warningsAsErrors = true
        checkDependencies = true
        // Dependabot reports new versions. A new release must not break the build.
        // README describes when to change the target SDK.
        disable += setOf("AndroidGradlePluginVersion", "GradleDependency", "NewerVersionAvailable", "OldTargetApi")
    }
}

dependencies {
    implementation(project(":car"))
    implementation(libs.car.app.automotive)
}
