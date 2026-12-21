package com.protonholograms.natives

import java.io.File
import java.nio.file.Files
import java.util.UUID

object Native {

    @JvmStatic
    external fun version(): String

    fun system(): String = "${System.getProperty("os.name")} ${System.getProperty("os.arch")}"

    fun load(folder: File): String? {
        val platform = platform() ?: return null
        val name = fileName(platform)
        val stream = Native::class.java.getResourceAsStream("/natives/$platform/$name") ?: return null
        folder.mkdirs()
        folder.listFiles()?.forEach { it.delete() }
        val copy = File(folder, "${UUID.randomUUID().toString().substring(0, 8)}-$name")
        stream.use { Files.copy(it, copy.toPath()) }
        System.load(copy.absolutePath)
        copy.deleteOnExit()
        return platform
    }

    private fun platform(): String? {
        val os = System.getProperty("os.name").lowercase()
        val arch = System.getProperty("os.arch").lowercase()
        val cpu = when (arch) {
            "amd64", "x86_64" -> "x64"
            "aarch64", "arm64" -> "arm64"
            else -> return null
        }
        return when {
            os.startsWith("windows") -> if (cpu == "x64") "windows-x64" else null
            os.contains("mac") || os.contains("darwin") -> "macos-$cpu"
            os.contains("linux") -> if (musl()) "linux-$cpu-musl" else "linux-$cpu"
            else -> null
        }
    }

    private fun fileName(platform: String): String = when {
        platform.startsWith("windows") -> "protonholograms.dll"
        platform.startsWith("macos") -> "libprotonholograms.dylib"
        else -> "libprotonholograms.so"
    }

    private fun musl(): Boolean {
        val maps = File("/proc/self/maps")
        if (maps.canRead()) {
            return maps.useLines { lines -> lines.any { it.contains("/ld-musl-") || it.contains("libc.musl-") } }
        }
        return File("/lib").listFiles()?.any { it.name.startsWith("ld-musl-") } == true
    }
}
