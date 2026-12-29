package com.protonholograms.imports

import com.protonholograms.display.Action
import com.protonholograms.display.Content
import com.protonholograms.display.Hologram
import com.protonholograms.display.HologramNames
import com.protonholograms.display.Pages
import com.protonholograms.display.Style

class DecentHolograms(private val soundKey: (String) -> String?) {

    class Converted(val hologram: Hologram, val left: List<String>)

    fun convert(name: String, data: Map<String, Any?>): Converted {
        if (data["enabled"] == false) error("it is switched off there")
        val left = LinkedHashSet<String>()
        val spot = (data["location"] as? String ?: error("it has no location")).split(':')
        val numbers = spot.drop(1).map { it.toDoubleOrNull() }
        if (numbers.size < 3 || null in numbers.take(3)) error("its location cannot be read")
        val written = (data["pages"] as? List<*>)?.filterIsInstance<Map<*, *>>() ?: listOf(data)
        val pages = written.map { page -> linesOf(page, left) }.map { it.ifEmpty { listOf("") } }
        val clicks = written.flatMapIndexed { at, page -> clicksOf(page, at + 1, left) }
        val height = pages[0].sumOf { if (it.startsWith("<item:") || it.startsWith("<head:")) THING else Content.ROW.toDouble() }
        val y = if (data["down-origin"] == true) numbers[1]!! else numbers[1]!! - height + Content.ROW
        val style = Style(
            distance = (data["display-range"] as? Number)?.toInt()?.takeIf { it != USUAL_RANGE }?.coerceIn(Style.MIN_DISTANCE, Style.MAX_DISTANCE),
            permission = (data["permission"] as? String)?.takeIf { it.isNotBlank() }?.let(Style::permission),
        )
        return Converted(Hologram(nameFor(name), spot[0], numbers[0]!!, y, numbers[2]!!, Pages(pages, 0, plain(clicks, pages.size)), style), left.toList())
    }

    private fun nameFor(name: String): String {
        val allowed = name.replace(Regex("[^A-Za-z0-9_-]"), "_").take(32)
        return if (HologramNames.valid(allowed) && !HologramNames.reserved(allowed)) allowed else "imported_$allowed".take(32)
    }

    private fun linesOf(page: Map<*, *>, left: MutableSet<String>): List<String> {
        val lines = page["lines"] as? List<*> ?: return emptyList()
        return lines.mapNotNull { line ->
            val content = ((line as? Map<*, *>)?.get("content") ?: line)?.toString().orEmpty()
            when {
                content.startsWith("#ICON:") -> itemOf(content.substringAfter(':').trim(), left)
                content.startsWith("#HEAD:") || content.startsWith("#SMALLHEAD:") -> itemOf(content.substringAfter(':').trim(), left)
                content.startsWith("#ENTITY:") -> null.also { left += "entity lines, which holograms here do not have yet" }
                else -> {
                    if (Regex("[{<]#?ANIM:|&u").containsMatchIn(content)) left += "text animations, which show as plain text"
                    LegacyText.toMiniMessage(content.replace(Regex("[{<]#?ANIM:[^}>]*[}>]|[{<]/#?ANIM[}>]"), ""))
                }
            }
        }
    }

    private fun itemOf(written: String, left: MutableSet<String>): String {
        val owner = Regex("^(?:PLAYER_HEAD|SKULL_ITEM(?::3)?)\\s*\\(([^)]+)\\)").find(written)?.groupValues?.get(1)?.trim()
        if (owner != null) return "<head:$owner>"
        val material = written.takeWhile { it.isLetterOrDigit() || it == '_' }.lowercase()
        if (written.length > material.length) left += "the extra data of an item, only its type came over"
        return "<item:$material>"
    }

    private fun clicksOf(page: Map<*, *>, number: Int, left: MutableSet<String>): List<Action> {
        val actions = page["actions"] as? Map<*, *> ?: return emptyList()
        return actions.entries.flatMap { (side, list) ->
            val word = side.toString().lowercase()
            if (word != "left" && word != "right") {
                left += "shift clicks"
                emptyList()
            } else {
                (list as? List<*>).orEmpty().mapNotNull { entry ->
                    val text = if (entry is Map<*, *>) entry.entries.first().let { "${it.key}:${it.value}" } else entry.toString()
                    val action = actionOf(text)
                    if (action == null) left += "the click action ${text.substringBefore(':')}"
                    try {
                        action?.let { Action.of("page $number $word $it") }
                    } catch (e: IllegalArgumentException) {
                        left += "the click action ${text.substringBefore(':')}, because ${e.message}"
                        null
                    }
                }
            }
        }
    }

    private fun actionOf(text: String): String? {
        val what = text.substringAfter(':', "").replace("{player}", PLAYER)
        return when (text.substringBefore(':').uppercase()) {
            "NEXT_PAGE" -> "page next"
            "PREV_PAGE" -> "page back"
            "PAGE" -> "page ${what.substringAfterLast(':')}"
            "COMMAND" -> "command $what"
            "CONSOLE" -> "console $what"
            "MESSAGE" -> "message ${LegacyText.toMiniMessage(what)}"
            "CONNECT" -> "server $what"
            "TELEPORT" -> "teleport ${what.replace(':', ' ')}"
            "SOUND" -> soundKey(what.substringBefore(':'))?.let { listOf(it, *what.split(':').drop(1).toTypedArray()).joinToString(" ").let { sound -> "sound $sound" } }
            else -> null
        }
    }

    private fun plain(clicks: List<Action>, pages: Int): List<Action> {
        val turns = clicks.filter { it.kind == Action.Kind.PAGE }
        val usual = turns.size == pages * 2 && turns.all { it.what == if (it.side == Action.Side.LEFT) Action.BACK else Action.NEXT }
        return if (usual && clicks.all { it.kind == Action.Kind.PAGE || it.kind == Action.Kind.SOUND }) emptyList() else clicks
    }

    private companion object {
        const val PLAYER = "{player}"
        const val USUAL_RANGE = 48
        const val THING = 0.6
    }
}
