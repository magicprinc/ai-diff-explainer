plugins {
    id("org.jetbrains.intellij.platform") version "2.12.0"
    kotlin("jvm") version "2.5.0"
}

group = "com.example"
version = "1.0.0"

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    intellijPlatform {
        // Cached 2024.3 distribution: same product/version as declared, no platform download.
        local("C:/Users/magic/.gradle/caches/9.9.4/transforms/c28a5c9545ff75242965f30a5d65758b/transformed/ideaIC-2024.3-win")
        bundledPlugin("Git4Idea")
    }
}

intellijPlatform {
    // No .form files and no @NotNull instrumentation needed; avoids an artifact that is not reachable.
    instrumentCode = false
}

kotlin {
    jvmToolchain(25)
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
        apiVersion.set(org.jetbrains.kotlin.gradle.dsl.KotlinVersion.KOTLIN_2_3)
        freeCompilerArgs.add("-Xjdk-release=21")
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(21)
}
