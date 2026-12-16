plugins {
    `kotlin-dsl`
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("org.snakeyaml:snakeyaml-engine:2.10")
    testImplementation(kotlin("test-junit"))
}

// The build logic's own tests run whenever it is rebuilt, so a broken check never reaches `quality`.
tasks.jar {
    finalizedBy(tasks.test)
}
