import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.CommonExtension
import com.android.build.api.dsl.LibraryExtension

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.spotless)
}

// README describes how to make the key. It must never be in this repository.
val uploadKeyFile = providers.gradleProperty("uploadKeyFile").orNull

/** Stops if the app has a library that is not in the license files. The name in the files can be the start of the group. */
abstract class CheckLicenses : DefaultTask() {
    @get:Input
    abstract val groups: SetProperty<String>

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val files: ConfigurableFileCollection

    @TaskAction
    fun check() {
        val known =
            files
                .flatMap { Regex("""\(([a-z0-9., ]+)\)""").findAll(it.readText()) }
                .flatMap { it.groupValues[1].split(", ") }
        val missing = groups.get().filter { group -> known.none { group == it || group.startsWith("$it.") } }
        if (missing.isNotEmpty()) {
            throw GradleException("Add the licenses of these libraries to src/main/assets/licenses: $missing")
        }
    }
}

fun groupsOf(app: ResolvedComponentResult): Set<String> {
    val found = mutableSetOf(app)
    val next = ArrayDeque(found)
    while (next.isNotEmpty()) {
        next
            .removeFirst()
            .dependencies
            .filterIsInstance<ResolvedDependencyResult>()
            .map { it.selected }
            .filterTo(next, found::add)
    }
    return found.mapNotNull { (it.id as? ModuleComponentIdentifier)?.group }.toSet()
}

/** The same for all Android modules. */
fun CommonExtension.configureAndroid() {
    compileSdk {
        version =
            release(37) {
                minorApiLevel = 2
            }
    }
    defaultConfig.minSdk = 29

    compileOptions.apply {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint.apply {
        warningsAsErrors = true
        // Dependabot reports new versions. A new release must not break the build.
        disable += setOf("AndroidGradlePluginVersion", "GradleDependency", "NewerVersionAvailable")
    }

    testOptions.unitTests.isIncludeAndroidResources = true
}

subprojects {
    plugins.withId("com.android.library") {
        extensions.configure<LibraryExtension> { configureAndroid() }
    }

    // The app for phones and the app for cars are one app on Google Play.
    plugins.withId("com.android.application") {
        extensions.configure<ApplicationExtension> {
            configureAndroid()

            defaultConfig {
                applicationId = "dk.arnested.shelters"
                targetSdk = 36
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
                named("release") {
                    // Without the upload key, the build uses a temporary test key. Google Play does not accept it.
                    signingConfig = signingConfigs.findByName("upload") ?: signingConfigs.getByName("debug")
                }
            }

            lint {
                checkDependencies = true
                // README describes when to change the target SDK.
                disable += "OldTargetApi"
            }
        }

        val checkLicenses =
            tasks.register<CheckLicenses>("checkLicenses") {
                groups =
                    configurations
                        .named("releaseRuntimeClasspath")
                        .flatMap { it.incoming.resolutionResult.rootComponent }
                        .map(::groupsOf)
                files.from(listOf(project, project(":core")).map { it.fileTree("src/main/assets/licenses") })
            }
        tasks.matching { it.name == "lint" }.configureEach { dependsOn(checkLicenses) }
    }
}

spotless {
    val ktlintVersion = libs.versions.ktlint.get()
    kotlin {
        target("*/src/**/*.kt")
        // The names of functions that draw on the screen start with a capital letter.
        ktlint(ktlintVersion).editorConfigOverride(
            mapOf(
                "ktlint_code_style" to "ktlint_official",
                "ktlint_function_naming_ignore_when_annotated_with" to "Composable",
            ),
        )
    }
    kotlinGradle {
        target("*.gradle.kts", "*/*.gradle.kts")
        ktlint(ktlintVersion)
    }
}
