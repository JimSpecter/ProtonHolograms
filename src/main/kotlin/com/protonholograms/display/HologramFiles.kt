package com.protonholograms.display

import io.fairyproject.log.Log
import org.yaml.snakeyaml.DumperOptions
import org.yaml.snakeyaml.Yaml
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

class HologramFiles(private val folder: File) {

    private val yaml = Yaml(DumperOptions().apply {
        defaultFlowStyle = DumperOptions.FlowStyle.BLOCK
        splitLines = false
    })

    fun loadAll(): List<Hologram> {
        folder.mkdirs()
        val files = folder.listFiles { file -> file.isFile && file.name.endsWith(".yml") } ?: return emptyList()
        return files.sortedBy { it.name }.mapNotNull(::read)
    }

    fun save(hologram: Hologram) {
        folder.mkdirs()
        val data = linkedMapOf<String, Any>(
            "world" to hologram.world,
            "x" to hologram.x,
            "y" to hologram.y,
            "z" to hologram.z,
            "text" to hologram.text,
        )
        val temp = File(folder, "${hologram.name}.yml.tmp")
        temp.writeText(yaml.dump(data), Charsets.UTF_8)
        Files.move(temp.toPath(), File(folder, "${hologram.name}.yml").toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    private fun read(file: File): Hologram? {
        val name = file.name.removeSuffix(".yml")
        return try {
            val data = file.reader(Charsets.UTF_8).use { yaml.load<Map<String, Any?>>(it) } ?: error("the file is empty")
            Hologram(
                name,
                data["world"] as? String ?: error("world is missing"),
                number(data, "x"),
                number(data, "y"),
                number(data, "z"),
                data["text"] as? String ?: error("text is missing"),
            )
        } catch (e: Exception) {
            Log.error("ProtonHolograms could not load holograms/${file.name} because ${e.message}. That hologram stays hidden until the file is fixed.")
            null
        }
    }

    private fun number(data: Map<String, Any?>, key: String): Double =
        (data[key] as? Number)?.toDouble() ?: error("$key is missing or not a number")
}
