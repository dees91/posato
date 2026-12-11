import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// PLATFORM-007: the local resolver that the Linux and the Windows helper both run. Neither helper may depend on the
// other, and both need the same parser of untrusted DNS packets, so it lives here once, with no dependencies.
plugins {
    alias(libs.plugins.kotlin.jvm)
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

dependencies {
    testImplementation(kotlin("test-junit"))
}
