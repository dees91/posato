import app.posato.buildlogic.PosatoLocale
import app.posato.buildlogic.PosatoLocales
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    application
}

kotlin {
    jvmToolchain(21)

    compilerOptions {
        allWarningsAsErrors.set(true)
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

application {
    mainClass.set("app.posato.control.MainKt")
    applicationName = "posato-control"
}

dependencies {
    implementation(libs.clikt)
    implementation(libs.kotlinx.serialization.json)
    // Reads the YAML front matter of the HELP-001 guide sources that `guide capture` takes.
    implementation(libs.snakeyaml.engine)

    testImplementation(kotlin("test-junit"))
}

// `guide capture` captures in every shipped language; the list comes from PosatoLocales, so a new language needs no edit here.
val shippedLanguages = tasks.register("shippedLanguages") {
    val output = layout.buildDirectory.dir("generated/languages")
    val lines = (listOf(PosatoLocale.ENGLISH) + PosatoLocales.SHIPPED).map { "${it.code}=${it.storeDirectory}" }
    inputs.property("languages", lines)
    outputs.dir(output)
    doLast {
        val file = output.get().file("app/posato/control/shipped-languages.properties").asFile
        file.parentFile.mkdirs()
        file.writeText(lines.joinToString("\n", postfix = "\n"))
    }
}

sourceSets.main {
    resources.srcDir(shippedLanguages)
}

tasks.register<Exec>("swiftFormatCheck") {
    group = "verification"
    description = "Checks formatting for the native accessibility bridge and the iOS driver sources."
    inputs.files(fileTree("native"), fileTree("ios-driver") { include("**/*.swift") })

    commandLine(
        "/usr/bin/xcrun",
        "swift",
        "format",
        "lint",
        "--recursive",
        "--strict",
        "native",
        "ios-driver/PosatoDriverHost",
        "ios-driver/PosatoDriverUITests",
    )
}

tasks.test {
    // Keeps test runs out of the shared run directory that real verification evidence lives in.
    environment("POSATO_RUNS_DIR", layout.buildDirectory.dir("test-runs").get().asFile.path)
}
