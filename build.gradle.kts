plugins {
    id("org.jetbrains.intellij.platform") version "2.12.0"
    kotlin("jvm") version "2.5.0"
}

group = "com.example"
version = "1.0.0"

val localIdePath = providers.gradleProperty("localIdePath").orNull
val skipIdeInstrumentation = providers.gradleProperty("skipIdeInstrumentation").orNull == "true"
require(!skipIdeInstrumentation || !localIdePath.isNullOrBlank()) {
    "skipIdeInstrumentation requires a local IDE (-PlocalIdePath)."
}

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    intellijPlatform {
        if (localIdePath == null) {
            intellijIdeaCommunity("2024.3")
        } else {
            local(localIdePath)
        }
        bundledPlugin("Git4Idea")
    }
}

intellijPlatform {
    instrumentCode = !skipIdeInstrumentation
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
