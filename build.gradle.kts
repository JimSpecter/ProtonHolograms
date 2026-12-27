import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.ByteArrayOutputStream
import java.io.IOException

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
    bukkitProperties().softDepends.add("PlaceholderAPI")
}

repositories {
    providers.gradleProperty("fairyRepo").orNull?.let { location ->
        exclusiveContent {
            forRepository { maven { url = File(location).toURI() } }
            filter { includeGroup("io.fairyproject") }
        }
    }
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://repo.imanity.dev/imanity-libraries")
    maven("https://repo.extendedclip.com/releases/")
}

dependencies {
    api("io.fairyproject:bukkit-bundles")
    api("io.fairyproject:bukkit-command")
    compileOnly("io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT")
    compileOnly("me.clip:placeholderapi:2.12.3")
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
    "windows-x64" to "x86_64-pc-windows-gnu",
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

fun runs(vararg command: String): Boolean = try {
    val process = ProcessBuilder(*command).redirectErrorStream(true).start()
    process.inputStream.readBytes()
    process.waitFor() == 0
} catch (e: IOException) {
    false
}

val nativeBuilds = nativeTargets.map { (platform, target) ->
    tasks.register<Exec>("native-$platform") {
        workingDir = file("native")
        inputs.dir("native/src")
        inputs.file("native/Cargo.toml")
        inputs.file("native/Cargo.lock")
        outputs.file("native/target/${target.removeSuffix(".2.17")}/release/${nativeFile(platform)}")
        commandLine("cargo", "zigbuild", "--release", "--target", target)
        if (target.endsWith("musl")) {
            environment("CARGO_TARGET_${target.uppercase().replace('-', '_')}_RUSTFLAGS", "-C target-feature=-crt-static")
        }
        val cargoErrors = ByteArrayOutputStream()
        errorOutput = cargoErrors
        isIgnoreExitValue = true
        doFirst {
            if (!runs("cargo", "--version")) {
                throw GradleException("Building ProtonHolograms needs Rust for its native part. Install it from https://rustup.rs and build again.")
            }
            if (!runs("cargo", "zigbuild", "--help")) {
                throw GradleException("Building ProtonHolograms needs cargo-zigbuild for its native part. Install it with 'cargo install cargo-zigbuild' and build again.")
            }
        }
        doLast {
            if (executionResult.get().exitValue != 0) {
                throw GradleException("The Rust build of the native part for $platform failed. If cargo says zig was not found, install zig from https://ziglang.org/download or with 'pip install ziglang'. Cargo said:\n$cargoErrors")
            }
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
