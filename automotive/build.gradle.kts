plugins {
    alias(libs.plugins.android.application)
}

// README describes how to make the key. It must never be in this repository.
val uploadKeyFile = providers.gradleProperty("uploadKeyFile").orNull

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

    signingConfigs {
        if (uploadKeyFile != null) {
            create("upload") {
                storeFile = file(uploadKeyFile)
                storePassword = providers.gradleProperty("uploadKeyPassword").get()
                keyAlias = "upload"
                keyPassword = storePassword
            }
        }
    }

    buildTypes {
        release {
            // Without the upload key, the build uses a temporary test key. Google Play does not accept it.
            signingConfig = signingConfigs.findByName("upload") ?: signingConfigs.getByName("debug")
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
