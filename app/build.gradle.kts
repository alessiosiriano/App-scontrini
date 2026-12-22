plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

// Version name comes from gradle.properties (single source of truth, checked against the git tag on release).
val appVersionName: String = providers.gradleProperty("appVersionName").get()
val appVersionCode: Int = semanticVersionToCode(appVersionName)

// Release signing is configured only when the CI provides the key (see docs/CHIAVE-DI-FIRMA.md).
val signingKeystoreFile: String? = providers.environmentVariable("SIGNING_KEYSTORE_FILE").orNull
val signingKeystorePassword: String? = providers.environmentVariable("SIGNING_KEYSTORE_PASSWORD").orNull
val signingKeyAlias = "app-scontrini"

android {
    namespace = "io.github.alessiosiriano.scontrini"
    // Compose 1.13 requires compiling against Android 17 QPR1 (API 37.1).
    compileSdk {
        version =
            release(37) {
                minorApiLevel = 1
            }
    }

    defaultConfig {
        applicationId = "io.github.alessiosiriano.scontrini"
        // Android 16. Chosen by the product owner: see DECISIONI.md.
        minSdk = 36
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersionName
    }

    signingConfigs {
        if (signingKeystoreFile != null && signingKeystorePassword != null) {
            create("release") {
                storeFile = file(signingKeystoreFile)
                storePassword = signingKeystorePassword
                keyAlias = signingKeyAlias
                keyPassword = signingKeystorePassword
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.findByName("release")
        }
        getByName("debug") {
            // Lets a test build live next to the installed release on the same phone.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        // Database tests run on the computer with Robolectric, which needs the app's resources.
        unitTests.isIncludeAndroidResources = true
        // The whole message of a failed test in the CI log, which is where it is read.
        unitTests.all { test ->
            test.testLogging.showStandardStreams = true
            test.testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        }
    }

    lint {
        abortOnError = true
        warningsAsErrors = true
        checkDependencies = true
        lintConfig = file("lint.xml")
    }
}

room {
    // Every schema version is kept in the repository: migrations are written and tested against these files.
    schemaDirectory("$projectDir/schemas")
}

kotlin {
    compilerOptions {
        allWarningsAsErrors = true
    }
}

dependencies {
    implementation(project(":core"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.room.runtime)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    // On-device text recognition with the Latin model bundled in the APK (no download, works offline).
    implementation(libs.mlkit.text.recognition)
    debugImplementation(libs.androidx.compose.ui.tooling)
    // An empty activity for the screen tests: only in the debug variant, never in the app that is published.
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
}

/** Maps "MAJOR.MINOR.PATCH" to a monotonically increasing Android versionCode (e.g. 1.2.3 -> 10203). */
fun semanticVersionToCode(version: String): Int {
    val match =
        Regex("""^(\d+)\.(\d{1,2})\.(\d{1,2})$""").matchEntire(version)
            ?: error("appVersionName must look like MAJOR.MINOR.PATCH (minor and patch below 100), was '$version'")
    val (major, minor, patch) = match.destructured
    return major.toInt() * 10_000 + minor.toInt() * 100 + patch.toInt()
}
