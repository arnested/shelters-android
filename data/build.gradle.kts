import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
        allWarningsAsErrors = true
    }
}

dependencies {
    implementation(libs.serialization.json)
    testImplementation(libs.kotlin.test)
}

tasks.test {
    for ((name, path) in mapOf(
        "bundledShelters" to "core/src/main/assets/shelters.geojson",
        "bundledRoads" to "car/src/main/assets/roads.json",
    )) {
        val bundled = rootProject.file(path)
        inputs.file(bundled).withPathSensitivity(PathSensitivity.NONE)
        systemProperty(name, bundled.path)
    }
}
