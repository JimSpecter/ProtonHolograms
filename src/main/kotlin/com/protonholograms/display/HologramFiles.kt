package com.protonholograms.display

import io.fairyproject.log.Log
import org.yaml.snakeyaml.DumperOptions
import org.yaml.snakeyaml.Yaml
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

class HologramFiles(
    private val folder: File,
    private val report: (String) -> Unit = { Log.error(it) },
) {

    private fun yaml() = Yaml(DumperOptions().apply {
        defaultFlowStyle = DumperOptions.FlowStyle.BLOCK
        splitLines = false
    })

    fun loadAll(): List<Hologram> {
        if (folder.exists() && !folder.isDirectory) {
            report("ProtonHolograms found a file named holograms where its holograms folder should be, so no holograms were loaded. Move that file away and restart.")
            return emptyList()
        }
        folder.mkdirs()
        val entries = folder.listFiles()
        if (entries == null) {
            report("ProtonHolograms could not read its holograms folder, so no holograms were loaded. Check that the server can read it.")
            return emptyList()
        }
        val loaded = ArrayList<Hologram>()
        val names = HashMap<String, String>()
        for (entry in entries.sortedBy { it.name }) {
            val fileName = entry.name
            when {
                fileName.startsWith(".") -> continue
                fileName.endsWith(".yml.tmp") -> skip(fileName, "it is left from a save that did not finish")
                !fileName.endsWith(".yml") -> skip(fileName, "hologram files end in .yml")
                entry.isDirectory -> skip(fileName, "it is a folder, not a file")
                !HologramNames.valid(fileName.removeSuffix(".yml")) -> skip(fileName, "hologram names can use letters, numbers, dashes and underscores, up to 32 characters")
                else -> {
                    val first = names.putIfAbsent(fileName.lowercase(), fileName)
                    if (first != null) skip(fileName, "holograms/$first has the same name apart from capital letters")
                    else read(entry)?.let(loaded::add)
                    if (first == null && HologramNames.reserved(fileName.removeSuffix(".yml"))) {
                        report("ProtonHolograms loaded holograms/$fileName, but Windows keeps that name for itself, so this folder cannot move to a Windows server. Give it another name.")
                    }
                }
            }
        }
        return loaded
    }

    fun save(hologram: Hologram, text: String = hologram.text, place: TextLine.Place = hologram.place) {
        folder.mkdirs()
        val data = linkedMapOf<String, Any>(
            "world" to place.world,
            "x" to place.x,
            "y" to place.y,
            "z" to place.z,
            "text" to text,
        )
        val temp = File(folder, "${hologram.name}.yml.tmp")
        temp.writeText(yaml().dump(data), Charsets.UTF_8)
        Files.move(temp.toPath(), File(folder, "${hologram.name}.yml").toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    fun presentNames(): Set<String> =
        folder.listFiles()?.filter { it.isFile && it.name.endsWith(".yml") }?.map { it.name.removeSuffix(".yml").lowercase() }?.toSet() ?: emptySet()

    fun delete(hologram: Hologram) {
        Files.deleteIfExists(File(folder, "${hologram.name}.yml").toPath())
    }

    private fun skip(fileName: String, reason: String) {
        report("ProtonHolograms skipped holograms/$fileName because $reason.")
    }

    private fun read(file: File): Hologram? {
        val name = file.name.removeSuffix(".yml")
        return try {
            val data = file.reader(Charsets.UTF_8).use { yaml().load<Map<String, Any?>>(it) } ?: error("the file is empty")
            val text = data["text"] as? String ?: error("text is missing")
            when (val refusal = HologramText.refusal(text)) {
                is HologramText.Refusal.Unsupported -> error("its text uses ${HologramText.describe(refusal.tags)}, which holograms cannot use")
                is HologramText.Refusal.TooLong -> error("one part of its text is ${refusal.bytes} bytes and the game allows ${HologramText.MAX_PART_BYTES}")
                HologramText.Refusal.Blank -> error("its text is empty")
                null -> Unit
            }
            Hologram(
                name,
                data["world"] as? String ?: error("world is missing"),
                number(data, "x"),
                number(data, "y"),
                number(data, "z"),
                text,
            )
        } catch (e: Exception) {
            report("ProtonHolograms could not load holograms/${file.name} because ${e.message}. That hologram stays hidden until the file is fixed.")
            null
        }
    }

    private fun number(data: Map<String, Any?>, key: String): Double {
        val value = (data[key] as? Number)?.toDouble() ?: error("$key is missing or not a number")
        if (value.isNaN() || value.isInfinite()) error("$key is not a real number")
        if (value < -WORLD_EDGE || value > WORLD_EDGE) error("$key is outside the world, which ends at 30,000,000")
        return value
    }

    private companion object {
        const val WORLD_EDGE = 30_000_000.0
    }
}
