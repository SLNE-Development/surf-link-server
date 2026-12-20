plugins {
    kotlin("jvm") version "2.4.21"
    id("com.gradleup.shadow") version "9.6.1"
    application
}

group = "dev.slne.surf"
version = "1.0.0"

repositories { mavenCentral() }

dependencies {
    implementation("net.minestom:minestom:2026.12.17a-26.4.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    implementation("org.slf4j:slf4j-simple:2.0.17")

    testImplementation(kotlin("test-junit5"))
    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

kotlin { jvmToolchain(25) }

application { mainClass = "dev.slne.surf.link.MainKt" }

tasks.test { useJUnitPlatform() }

tasks.shadowJar {
    archiveFileName = "surf-link-server.jar"
    filesMatching(listOf("META-INF/services/**", "META-INF/*.kotlin_module")) {
        duplicatesStrategy = DuplicatesStrategy.INCLUDE
    }
    mergeServiceFiles()
}

tasks.build { dependsOn(tasks.shadowJar) }
