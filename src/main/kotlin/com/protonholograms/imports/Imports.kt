package com.protonholograms.imports

import com.protonholograms.display.Hologram
import org.yaml.snakeyaml.Yaml
import java.io.File

class Imports(private val plugins: File, soundKey: (String) -> String?) {

    class Result(val holograms: List<Hologram>, val notes: List<String>)

    private val decentHolograms = DecentHolograms(soundKey)

    fun found(): Map<String, Int> = SOURCES.associateWith { files(it).size }.filterValues { it > 0 }

    fun read(source: String): Result? {
        val name = SOURCES.firstOrNull { it.equals(source, ignoreCase = true) } ?: return null
        val holograms = ArrayList<Hologram>()
        val notes = ArrayList<String>()
        for (file in files(name)) {
            val from = file.nameWithoutExtension
            try {
                val data = file.reader(Charsets.UTF_8).use { Yaml().load<Any?>(it) } as? Map<*, *> ?: error("the file is empty")
                val converted = decentHolograms.convert(from, data.entries.associate { it.key.toString() to it.value })
                holograms += converted.hologram
                if (converted.hologram.name != from) notes += "$from is now named ${converted.hologram.name}."
                converted.left.forEach { notes += "$from came over without $it." }
            } catch (e: Exception) {
                notes += "$from did not come over, because ${e.message?.lineSequence()?.first() ?: e.javaClass.simpleName}."
            }
        }
        return Result(holograms, notes)
    }

    private fun files(source: String): List<File> =
        File(plugins, "$source/holograms").walk().filter { it.isFile && it.extension == "yml" }.sortedBy { it.path }.toList()

    companion object {
        val SOURCES = listOf("DecentHolograms")
    }
}
