plugins {
    // Resolves and downloads the JDK required by the toolchain (Java 21) when it is not installed locally.
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "axiom-backend"
