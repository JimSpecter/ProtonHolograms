package com.protonholograms.imports

import com.protonholograms.display.Action
import com.protonholograms.display.Hologram
import com.protonholograms.display.Pages
import com.protonholograms.display.PlaceholderText
import com.protonholograms.display.Style
import java.io.File

class DecentHolograms(private val things: OldThings) : Source {

    override val name = "DecentHolograms"

    override fun holograms(folder: File): List<Old> {
        val files = File(folder, "holograms").walk().filter { it.isFile && it.extension == "yml" }.sortedBy { it.path }.toList()
        if (files.isEmpty()) return emptyList()
        val symbols = try {
            OldFiles.words(OldFiles.read(File(folder, "config.yml"))["custom-replacements"]).ifEmpty { usualSymbols }
        } catch (e: Exception) {
            usualSymbols
        }
        return files.map { file ->
            val from = file.nameWithoutExtension.let { if (it.length > PREFIX.length && it.startsWith(PREFIX, ignoreCase = true)) it.substring(PREFIX.length) else it }
            Old(from) { name, left -> Reading(from, symbols, left).read(name, OldFiles.read(file)) }
        }
    }

    private inner class Reading(private val from: String, private val symbols: Map<String, String>, private val left: MutableSet<String>) {

        fun read(name: String, data: Map<String, Any?>): Hologram {
            if (data["enabled"] == false) error("it is switched off there")
            val spot = (data["location"] as? String ?: error("it has no location")).replace(',', '.').split(':')
            val at = spot.drop(1).map { it.toDoubleOrNull() }
            if (at.size < 3 || null in at.take(3)) error("its location cannot be read")
            val permission = (data["permission"] as? String)?.trim()?.takeIf { it.isNotEmpty() }?.let {
                Style.permission(it) ?: error("its permission $it cannot be used here, and without it everyone would see it")
            }
            val distance = (data["display-range"] as? Number)?.toInt()?.let { OldFiles.distance(it, left) }
            val flags = flags(data)
            val written = (data["pages"] as? List<*>)?.filterIsInstance<Map<*, *>>()?.ifEmpty { null } ?: listOf(data)
            val pages = written.map { linesOf(it, flags).ifEmpty { listOf("") } }
            val clicks = if ("DISABLE_ACTIONS" in flags) emptyList() else written.flatMapIndexed { index, page -> clicksOf(page, index + 1, spot[0]) }
            val hangs = data["down-origin"] != true
            if (!hangs && pages.map { OldFiles.tallest(listOf(it)) }.distinct().size > 1) left += "its pages line up at the top here"
            val y = if (hangs) at[1]!! - OldFiles.tallest(pages) else at[1]!!
            return Hologram(name, spot[0], at[0]!!, y, at[2]!!, turning(pages, clicks), Style(distance = distance, permission = permission))
        }

        private fun turning(pages: List<List<String>>, clicks: List<Action>): Pages {
            if (pages.size == 1) return Pages(pages, 0, clicks.filter { it.kind != Action.Kind.PAGE })
            if (usual(clicks, pages.size)) return Pages(pages)
            if (clicks.any { it.kind == Action.Kind.PAGE }) return Pages(pages, 0, clicks)
            left += "nothing turns its pages, as it was there"
            return Pages(pages, Pages.NEVER, clicks)
        }

        private fun usual(clicks: List<Action>, pages: Int): Boolean {
            val (turns, others) = clicks.partition { it.kind == Action.Kind.PAGE }
            return turns.size == pages * 2 && turns.none { it.needs.isNotEmpty() } && others.all { it.kind == Action.Kind.SOUND } &&
                turns.all { it.what == if (it.side == Action.Side.LEFT) Action.BACK else Action.NEXT }
        }

        private fun flags(data: Map<*, *>): Set<String> {
            val flags = (data["flags"] as? List<*>).orEmpty().map { it.toString().uppercase() }.toSet()
            if ("DISABLE_PLACEHOLDERS" in flags) left += "its placeholders are filled in here"
            return flags
        }

        private fun linesOf(page: Map<*, *>, flags: Set<String>): List<String> {
            val lines = when (val written = page["lines"]) {
                is List<*> -> written
                is Map<*, *> -> written.entries.sortedBy { it.key.toString().toIntOrNull() ?: Int.MAX_VALUE }.map { it.value }
                else -> emptyList()
            }
            return lines.mapNotNull { line ->
                val data = line as? Map<*, *> ?: mapOf("content" to line)
                val permission = (data["permission"] as? String)?.trim().orEmpty()
                if (permission.isNotEmpty()) {
                    left += "a line only players with $permission could see was left out"
                    return@mapNotNull null
                }
                if (listOf("offsetX", "offsetZ").any { (data[it] as? Number)?.toDouble() ?: 0.0 != 0.0 }) left += "a line that sat to the side is in the middle here"
                lineOf(data["content"]?.toString() ?: BLANK, "DISABLE_ANIMATIONS" in flags + flags(data))
            }
        }

        private fun lineOf(content: String, still: Boolean): String? {
            val kind = content.substringBefore(':').uppercase()
            val what = content.substringAfter(':', "")
            return when (kind) {
                "#ICON", "#HEAD", "#SMALLHEAD" -> itemOf(what)
                "#ENTITY" -> null.also { left += "a line with an entity was left out" }
                else -> {
                    val plain = symbols.entries.fold(content) { text, symbol -> text.replace(symbol.key, symbol.value) }
                    val quiet = DecentText.still(plain)
                    if (quiet != plain && !still) left += "its moving text stands still here"
                    DecentText.toMiniMessage(quiet)
                }
            }
        }

        private fun itemOf(written: String): String? {
            var rest = written
            fun cut(start: Char, end: Char): String? {
                val from = rest.indexOf(start)
                val to = rest.lastIndexOf(end)
                if (from <= 0 || to <= from) return null
                return rest.substring(from + 1, to).also { rest = rest.removeRange(from, to + 1) }
            }
            val owner = cut('(', ')')?.trim().orEmpty()
            val data = cut('{', '}')
            val glint = ENCHANTED in rest
            val word = rest.replace(ENCHANTED, "").trim().substringBefore(' ')
            val type = word.substringBefore(':')
            if (PlaceholderText.names(word).isNotEmpty()) {
                left += "an item whose type comes from a placeholder needs a name like diamond_sword from it"
                return "<item:$word>"
            }
            if (owner.isNotEmpty() && ("HEAD" in type.uppercase() || "SKULL" in type.uppercase())) {
                if (headOwner.matches(owner)) return "<head:$owner>"
                left += "the skin of a head was left out"
                return "<item:player_head>"
            }
            val model = data?.let(modelData::find)?.groupValues?.get(1)?.toDoubleOrNull()?.toInt()
            val item = things.item(type, word.substringAfter(':', "").toIntOrNull() ?: 0, glint, model)
            if (item == null) {
                left += "the item $type was left out, because this server does not know it"
                return null
            }
            if (!item.whole || data != null && data.replace(modelData, "").any(Char::isLetterOrDigit)) left += "the extra data of its $type was left out"
            return "<item:${item.written}>"
        }

        private fun clicksOf(page: Map<*, *>, number: Int, world: String): List<Action> {
            val actions = page["actions"] as? Map<*, *> ?: return emptyList()
            return actions.entries.flatMap { (side, list) ->
                val word = side.toString().lowercase()
                val entries = (list as? List<*>).orEmpty().map { entry -> if (entry is Map<*, *>) entry.entries.first().let { "${it.key}:${it.value}" } else entry.toString() }
                if (word != "left" && word != "right") {
                    if (entries.isNotEmpty()) left += "its shift clicks do nothing here"
                    emptyList()
                } else {
                    clicksOf(entries, "page $number $word", world)
                }
            }
        }

        private fun clicksOf(entries: List<String>, where: String, world: String): List<Action> {
            val clicks = ArrayList<Action>()
            var needs = ""
            for (entry in entries) {
                val kind = entry.substringBefore(':').uppercase()
                val what = entry.substringAfter(':', "").trim()
                if (kind == "PERMISSION") {
                    if (Style.permission(what) == null) {
                        left += "the clicks behind its permission $what were left out"
                        return clicks
                    }
                    needs += " permission $what"
                    continue
                }
                val action = actionOf(kind, what, world) ?: continue
                try {
                    clicks += Action.of("$where$needs $action")
                } catch (e: IllegalArgumentException) {
                    left += "its $kind click was left out, because ${e.message}"
                }
            }
            return clicks
        }

        private fun actionOf(kind: String, what: String, world: String): String? = when (kind) {
            "NONE" -> null
            "NEXT_PAGE" -> if (what.isEmpty() || what == from) "page next" else elsewhere()
            "PREV_PAGE" -> if (what.isEmpty() || what == from) "page back" else elsewhere()
            "PAGE" -> if (':' !in what || what.substringBeforeLast(':') == from) "page ${what.substringAfterLast(':')}" else elsewhere()
            "COMMAND" -> if (what.startsWith("/")) "command $what" else null.also { left += "a click that makes the player say something was left out" }
            "CONSOLE" -> "console $what"
            "MESSAGE" -> "message ${DecentText.toMiniMessage(DecentText.still(what))}"
            "CONNECT" -> "server $what"
            "TELEPORT" -> {
                val words = what.replace(',', '.').split(':')
                "teleport " + (if (words.size == 3 || words.size == 5) listOf(world) + words else words).joinToString(" ")
            }
            "SOUND" -> {
                val words = what.split(':')
                val sound = things.sound(words[0])
                if (sound == null) left += "the sound ${words[0]} was left out, because this server does not know it"
                sound?.let { (listOf("sound", it) + if (words.size >= 3) words.subList(1, 3) else emptyList()).joinToString(" ") }
            }
            else -> null.also { left += "its $kind click was left out" }
        }

        private fun elsewhere(): String? = null.also { left += "a click that turns another hologram was left out" }
    }

    private companion object {
        const val PREFIX = "hologram_"
        const val BLANK = "Blank Line"
        const val ENCHANTED = "!ENCHANTED"
        val modelData = Regex("\"?CustomModelData\"?\\s*:\\s*([0-9.]+)[a-zA-Z]?")
        val headOwner = Regex("(?!HEADDATABASE_)[.A-Za-z0-9_]{1,17}|eyJ[A-Za-z0-9+/=]+|[^\\s()]*(%[^%\\s<>]+%|\\{player})[^\\s()]*")
        val usualSymbols = mapOf(
            "[x]" to "\u2588",
            "[X]" to "\u2588",
            "[/]" to "\u258C",
            "[,]" to "\u2591",
            "[,,]" to "\u2592",
            "[,,,]" to "\u2593",
            "[p]" to "\u2022",
            "[P]" to "\u2022",
            "[|]" to "\u23B9",
        )
    }
}

internal object DecentText {

    private const val HEX = "#([0-9A-Fa-f]{6})"
    private val spread = Regex("[<{]$HEX[>}]((?:(?![<{]#[0-9A-Fa-f]{6}[>}]).)*)[<{]/$HEX[>}]|<RAINBOW[0-9]{1,3}>(.*?)</RAINBOW>")
    private val moving = Regex("&u|[<{]/?#?ANIM(:[^>}]*)?[>}]")
    private val looks = listOf("&l", "&n", "&o", "&k", "&m")

    fun still(text: String): String = text.replace(moving, "")

    fun toMiniMessage(text: String): String {
        val spreads = spread.findAll(text).toList()
        if (spreads.isEmpty()) return LegacyText.toMiniMessage(text, bare = true)
        val out = StringBuilder()
        var from = 0
        var now = ""
        for (match in spreads) {
            val (first, inside, last, rainbow) = match.destructured
            val inner = inside + rainbow
            val look = looks.filter(inner::contains).joinToString("")
            val body = LegacyText.toMiniMessage(look + looks.fold(inner) { rest, code -> rest.replace(code, "") }, close = true)
            out.append(between(now, text.substring(from, match.range.first)))
            out.append(if (first.isEmpty()) "<rainbow>$body</rainbow>" else "<gradient:#$first:#$last>$body</gradient>")
            now = (if (last.isEmpty()) "" else "&#$last") + look
            from = match.range.last + 1
        }
        return out.append(between(now, text.substring(from))).toString()
    }

    private fun between(now: String, text: String): String =
        if (text.isEmpty()) "" else LegacyText.toMiniMessage(now + text, bare = true, close = true)
}
