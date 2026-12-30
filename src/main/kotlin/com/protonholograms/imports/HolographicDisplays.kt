package com.protonholograms.imports

import com.protonholograms.display.Hologram
import com.protonholograms.display.Pages
import com.protonholograms.display.Style
import java.io.File

class HolographicDisplays(private val things: OldThings) : Source {

    private class Spot(val world: String, val x: Double, val y: Double, val z: Double)

    override val name = "HolographicDisplays"

    override fun holograms(folder: File): List<Old> {
        val holograms = OldFiles.read(File(folder, "database.yml")).filterValues { it is Map<*, *> }
        if (holograms.isEmpty()) return emptyList()
        val symbols = OldFiles.words(OldFiles.read(File(folder, "custom-placeholders.yml"))["placeholders"])
        val range = (OldFiles.read(File(folder, "config.yml"))["holograms-view-range"] as? Number)?.toInt()
        return holograms.map { (from, section) -> Old(from) { name, left -> read(name, OldFiles.section(section), symbols, range, left) } }
    }

    private fun read(name: String, data: Map<String, Any?>, symbols: Map<String, String>, range: Int?, left: MutableSet<String>): Hologram {
        val spot = spotOf(data)
        val written = (data["lines"] as? List<*>).orEmpty().map { it?.toString().orEmpty() }
        if (written.isEmpty()) error("it has no lines")
        val items = OldItems(things, left)
        val lines = written.mapNotNull { line ->
            if (line.startsWith(ICON, ignoreCase = true)) itemOf(line.substring(ICON.length), items) else textOf(line, symbols, left)
        }
        val pages = listOf(lines.ifEmpty { listOf("") })
        return Hologram(name, spot.world, spot.x, spot.y - OldFiles.tallest(pages), spot.z, Pages(pages), Style(distance = range?.let { OldFiles.distance(it, left) }))
    }

    private fun spotOf(data: Map<String, Any?>): Spot {
        val position = OldFiles.section(data["position"])
        val words = if (position.isEmpty()) (data["location"] as? String ?: error("it has no position")).split(',').map(String::trim)
        else listOf("world", "x", "y", "z").map { position[it]?.toString().orEmpty() }
        val at = words.drop(1).map { it.toDoubleOrNull() }
        if (words[0].isEmpty() || at.size < 3 || null in at.take(3)) error("its position cannot be read")
        return Spot(words[0], at[0]!!, at[1]!!, at[2]!!)
    }

    private fun itemOf(written: String, items: OldItems): String? {
        val from = written.indexOf('{')
        val to = written.lastIndexOf('}')
        val data = if (from > 0 && to > from) written.substring(from, to + 1) else null
        val word = (if (data == null) written else written.removeRange(from, to + 1)).replace(" ", "")
        return items.line(word, false, data)
    }

    private fun textOf(written: String, symbols: Map<String, String>, left: MutableSet<String>): String {
        val text = symbols.entries.fold(written) { text, symbol -> text.replace(symbol.key, symbol.value) }.replace("&u", "{rainbow}")
        return LegacyText.toMiniMessage(value.replace(text) { valueOf(it, left) })
    }

    private fun valueOf(match: MatchResult, left: MutableSet<String>): String {
        val argument = match.groupValues[2].trim()
        return when (val word = match.groupValues[1].lowercase()) {
            "papi" -> "%$argument%"
            "player" -> "{player}"
            "empty" -> ""
            "rainbow" -> "".also { left += "its moving colours stand still here" }
            "displayname" -> "%player_displayname%".also { left += "$it needs the Player part of PlaceholderAPI" }
            "online", "max_players" -> if (argument.isEmpty()) "%server_$word%".also { left += "$it needs the Server part of PlaceholderAPI" } else unknown(match, left)
            "animation", "world", "time", "status", "motd", "motd2" -> unknown(match, left)
            else -> match.value
        }
    }

    private fun unknown(match: MatchResult, left: MutableSet<String>): String = match.value.also { left += "$it is only text here, so put a PlaceholderAPI placeholder in its place" }

    private companion object {
        const val ICON = "icon:"
        val value = Regex("\\{\\s*([A-Za-z0-9_]+)\\s*(?::([^}]*))?}")
    }
}
