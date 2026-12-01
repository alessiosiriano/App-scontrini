// "Laboratorio": a separate test app (M6, prova D2) that measures an on-device language model on the receipt
// corpus. It has its own application id and never touches the receipts app or its data.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "io.github.alessiosiriano.scontrini.lab"
    compileSdk {
        version =
            release(37) {
                minorApiLevel = 1
            }
    }

    defaultConfig {
        applicationId = "io.github.alessiosiriano.scontrini.lab"
        minSdk = 36
        targetSdk = 37
        versionCode = 1
        versionName = "lab-0.1.0"
    }

    buildTypes {
        getByName("release") {
            // A test tool: no shrinking, so that the model library keeps every class it loads by reflection.
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    lint {
        abortOnError = true
        warningsAsErrors = true
        lintConfig = rootProject.file("app/lint.xml")
    }
}

// The receipts of the test corpus (invented ones in this public repository), read by the app as assets: the same
// lines the parser tests use.
androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addStaticSourceDirectory(
            rootProject.file("core/src/test/resources/corpus").absolutePath,
        )
    }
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
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.mediapipe.tasks.genai)

    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.junit4)
}
