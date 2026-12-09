import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Builds the table of product words shipped in the app (core/src/main/resources/scontrini-product-words.txt) from
// the open product databases. Runs on GitHub Actions only (workflow "Tabella prodotti"), never on the phone.
plugins {
    alias(libs.plugins.kotlin.jvm)
    application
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

application {
    mainClass = "io.github.alessiosiriano.scontrini.tools.productdb.MainKt"
}

tasks.named<JavaExec>("run") {
    // Paths given on the command line are relative to the repository.
    workingDir = rootDir
}

dependencies {
    implementation(project(":core"))
    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.junit4)
}
