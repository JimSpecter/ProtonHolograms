import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("java-library")
    kotlin("jvm") version "2.3.21"
    id("io.fairyproject") version "0.8.8b3-SNAPSHOT"
    id("io.spring.dependency-management") version "1.1.7"
    id("com.gradleup.shadow") version "9.4.2"
}

fairy {
    name.set("ProtonHolograms")
    mainPackage.set("com.protonholograms")
    fairyPackage.set("com.protonholograms.fairy")
    bukkitProperties().bukkitApi = "1.13"
    bukkitProperties().foliaSupported = true
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://repo.imanity.dev/imanity-libraries")
}

dependencies {
    api("io.fairyproject:bukkit-bundles")
    api("io.fairyproject:bukkit-command")
    compileOnly("io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT")
}

java {
    sourceCompatibility = JavaVersion.VERSION_1_8
    targetCompatibility = JavaVersion.VERSION_1_8
}

configurations.compileClasspath {
    attributes {
        attribute(TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, 21)
    }
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_1_8)
    }
}

val nativeTargets = linkedMapOf(
    "windows-x64" to "x86_64-pc-windows-msvc",
    "linux-x64" to "x86_64-unknown-linux-gnu.2.17",
    "linux-arm64" to "aarch64-unknown-linux-gnu.2.17",
    "linux-x64-musl" to "x86_64-unknown-linux-musl",
    "linux-arm64-musl" to "aarch64-unknown-linux-musl",
    "macos-x64" to "x86_64-apple-darwin",
    "macos-arm64" to "aarch64-apple-darwin",
)

fun nativeFile(platform: String) = when {
    platform.startsWith("windows") -> "protonholograms.dll"
    platform.startsWith("macos") -> "libprotonholograms.dylib"
    else -> "libprotonholograms.so"
}

val nativeBuilds = nativeTargets.map { (platform, target) ->
    tasks.register<Exec>("native-$platform") {
        workingDir = file("native")
        inputs.dir("native/src")
        inputs.file("native/Cargo.toml")
        outputs.file("native/target/${target.removeSuffix(".2.17")}/release/${nativeFile(platform)}")
        if (target.endsWith("msvc")) {
            commandLine("cargo", "build", "--release", "--target", target)
        } else {
            commandLine("cargo", "zigbuild", "--release", "--target", target)
        }
        if (target.endsWith("musl")) {
            environment("CARGO_TARGET_${target.uppercase().replace('-', '_')}_RUSTFLAGS", "-C target-feature=-crt-static")
        }
    }
}

val natives = tasks.register<Sync>("natives") {
    dependsOn(nativeBuilds)
    nativeTargets.forEach { (platform, target) ->
        from("native/target/${target.removeSuffix(".2.17")}/release/${nativeFile(platform)}") {
            into(platform)
        }
    }
    into(layout.buildDirectory.dir("natives"))
}

tasks.processResources {
    from(natives) {
        into("natives")
    }
}

tasks.shadowJar {
    archiveFileName.set("ProtonHolograms-${project.version}.jar")
    manifest {
        attributes("Implementation-Version" to project.version)
    }
    relocate("io.fairyproject", "com.protonholograms.fairy")
    relocate("net.kyori", "com.protonholograms.libs.kyori")
    relocate("com.cryptomorin.xseries", "com.protonholograms.libs.xseries")
    relocate("org.yaml.snakeyaml", "com.protonholograms.libs.snakeyaml")
    relocate("com.google.gson", "com.protonholograms.libs.gson")
    relocate("com.github.retrooper.packetevents", "com.protonholograms.libs.packetevents")
    relocate("io.github.retrooper.packetevents", "com.protonholograms.libs.packetevents")
}

tasks.build {
    dependsOn(tasks.shadowJar)
}
