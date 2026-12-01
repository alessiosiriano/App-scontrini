import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    // Lets Android lint analyze this module too (the app runs lint with checkDependencies).
    alias(libs.plugins.android.lint)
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

lint {
    abortOnError = true
    warningsAsErrors = true
}

dependencies {
    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.junit4)
}
