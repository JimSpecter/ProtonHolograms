package com.protonholograms.imports

import com.protonholograms.display.Content
import com.protonholograms.display.Hologram
import com.protonholograms.display.Style
import org.yaml.snakeyaml.Yaml
import java.io.File

interface Source {

    val name: String

    fun holograms(folder: File): List<Old>

    fun missed(folder: File): String? = null
}

class Old(val name: String, val convert: (String, MutableSet<String>) -> Hologram)

interface OldThings {

    class Item(val written: String, val whole: Boolean = true)

    fun sound(name: String): String?

    fun item(name: String, data: Int, glint: Boolean, model: Int?): Item?

    fun item(saved: Map<*, *>): Item?

    fun block(name: String): String?
}

internal object OldFiles {

    fun read(file: File): Map<String, Any?> {
        if (!file.isFile) return emptyMap()
        val data = file.reader(Charsets.UTF_8).use { Yaml().load<Any?>(it) } as? Map<*, *> ?: return emptyMap()
        return section(data)
    }

    fun section(value: Any?): Map<String, Any?> = (value as? Map<*, *>)?.entries?.associate { it.key.toString() to it.value }.orEmpty()

    fun words(value: Any?): Map<String, String> = section(value).filterValues { it != null }.mapValues { it.value.toString() }

    fun tallest(pages: List<List<String>>): Double = pages.maxOf { lines -> lines.sumOf { if (thing.containsMatchIn(it)) THING else Content.ROW.toDouble() } }

    fun distance(blocks: Int, left: MutableSet<String>): Int? {
        val here = blocks.coerceIn(Style.MIN_DISTANCE, Style.MAX_DISTANCE)
        if (here != blocks) left += "its distance of $blocks blocks is $here here"
        return here.takeIf { it != USUAL_DISTANCE }
    }

    private const val THING = 0.6
    private const val USUAL_DISTANCE = 48
    private val thing = Regex("^<(item|block|head):")
}
