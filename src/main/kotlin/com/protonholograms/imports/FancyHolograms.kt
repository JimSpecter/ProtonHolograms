package com.protonholograms.imports

import com.protonholograms.display.Hologram
import com.protonholograms.display.Pages
import com.protonholograms.display.Style
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.minimessage.internal.parser.TokenParser
import net.kyori.adventure.text.minimessage.internal.parser.TokenType
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver
import net.kyori.adventure.text.minimessage.tag.standard.StandardTags
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

class FancyHolograms(private val things: OldThings) : Source {

    private class Look(val lines: List<String>, val size: Double, val up: Double, val middle: Double)

    override val name = "FancyHolograms"

    override fun holograms(folder: File): List<Old> {
        val data = OldFiles.read(File(folder, FILE))
        if (data["version"] != VERSION) return emptyList()
        val usual = (OldFiles.read(File(folder, "config.yml"))["visibility_distance"] as? Number)?.toInt() ?: USUAL_DISTANCE
        return OldFiles.section(data["holograms"]).map { (from, section) ->
            Old(from) { name, left -> read(from, name, OldFiles.section(section), usual, left) }
        }
    }

    override fun missed(folder: File): String? {
        if (File(folder, "data/holograms").walk().any { it.isFile && it.extension == "json" }) return "FancyHolograms 3 keeps its holograms in data/holograms, which cannot be brought over yet."
        val data = OldFiles.read(File(folder, FILE))
        return if (data["holograms"] == null || data["version"] == VERSION) null else "FancyHolograms kept its holograms in an older file there, which cannot be brought over."
    }

    private fun read(from: String, name: String, data: Map<String, Any?>, usual: Int, left: MutableSet<String>): Hologram {
        val permission = permissionOf(from, data)
        val spot = OldFiles.section(data["location"])
        val facing = Style.Facing.of(data["billboard"]?.toString().orEmpty()) ?: Style.Facing.CENTER
        val yaw = number(spot, "yaw")
        val scale = listOf("scale_x", "scale_y", "scale_z").map { number(data, it, 1.0) }
        val moved = listOf("translation_x", "translation_y", "translation_z").map { number(data, it) }
        if (scale.distinct().size > 1) left += "it is as wide and deep as it is tall here"
        val look = lookOf(data, scale[1], left)
        val size = look.size.toFloat().coerceIn(Style.MIN_SIZE, Style.MAX_SIZE)
        if (size != look.size.toFloat()) left += "its size is $size here"
        val sideways = moved[0] + look.middle
        val forward = moved[2] + look.middle
        val turned = facing == Style.Facing.FIXED || facing == Style.Facing.HORIZONTAL
        val angle = Math.toRadians(-yaw)
        if (!turned && (sideways != 0.0 || forward != 0.0)) left += "it is in the middle of its place here"
        if (facing != Style.Facing.CENTER && facing != Style.Facing.HORIZONTAL && number(spot, "pitch") != 0.0) left += "it no longer leans"
        left += lost(data)
        val distance = OldFiles.distance((data["visibility_distance"] as? Number)?.toInt()?.takeIf { it > 0 } ?: usual, left)
        return Hologram(
            name,
            spot["world"] as? String ?: error("it has no world"),
            number(spot, "x") + if (turned) sideways * cos(angle) + forward * sin(angle) else 0.0,
            number(spot, "y") + moved[1] + look.up,
            number(spot, "z") + if (turned) forward * cos(angle) - sideways * sin(angle) else 0.0,
            Pages(listOf(look.lines)),
            Style(facing, backgroundOf(data["background"]?.toString(), left), data["text_shadow"] == true, size, distance, permission),
            (((yaw % 360) + 360) % 360).toFloat(),
        )
    }

    private fun lookOf(data: Map<String, Any?>, scale: Double, left: MutableSet<String>): Look = when (val type = data["type"]?.toString()?.uppercase()) {
        "TEXT" -> {
            val written = (data["text"] as? List<*>).orEmpty().map { it?.toString().orEmpty() }
            if (written.isEmpty()) error("it has no text")
            Look(FancyText.lines(written, left), scale, 0.0, 0.0)
        }
        "ITEM" -> {
            val item = things.item(OldFiles.section(data["item"])) ?: error("its item cannot be read")
            if (!item.whole) left += "the extra data of its item was left out"
            Look(listOf("<item:${item.written}>"), scale / THING, -MIDDLE * scale / THING, 0.0)
        }
        "BLOCK" -> {
            val written = data["block"]?.toString() ?: "GRASS_BLOCK"
            val block = things.block(written) ?: error("this server does not know the block $written")
            Look(listOf("<block:$block>"), scale / THING, scale / 2 - MIDDLE * scale / THING, scale / 2)
        }
        else -> error("it is a ${type ?: "hologram without a type"}, which is not known here")
    }

    private fun permissionOf(from: String, data: Map<String, Any?>): String? {
        val seen = data["visibility"]?.toString()?.uppercase()?.takeIf { it in listOf(ALL, SOME, MANUAL) } ?: if (data["visible_by_default"] == false) SOME else ALL
        if (seen == MANUAL) error("another plugin there picks who can see it")
        if (seen == ALL) return null
        return Style.permission("fancyholograms.viewhologram.$from") ?: error("its name cannot be part of a permission here, and without one everyone would see it")
    }

    private fun backgroundOf(written: String?, left: MutableSet<String>): Int? {
        if (written == null) return null
        if (written.equals("transparent", ignoreCase = true)) return 0
        val colour = if (written.startsWith("#")) {
            written.substring(1).toLongOrNull(16)?.toInt()?.let { if (written.length == 7) it or SOLID else it }
        } else {
            NamedTextColor.NAMES.value(written.lowercase().trim().replace(' ', '_'))?.let { it.value() or NEARLY_SOLID }
        }
        if (colour == null) left += "its background $written was left out"
        return colour
    }

    private fun lost(data: Map<String, Any?>): List<String> = listOfNotNull(
        "it can no longer be seen through walls".takeIf { data["see_through"] == true },
        "its lines are centered here".takeIf { data["text_alignment"]?.toString()?.lowercase() in listOf("left", "right") },
        "it has the light of its place here".takeIf { number(data, "block_brightness", -1.0) > -1 || number(data, "sky_brightness", -1.0) > -1 },
        "its shadow on the ground is gone".takeIf { number(data, "shadow_radius") > 0 },
        data["linkedNpc"]?.let { "it no longer follows the npc $it" },
    )

    private fun number(data: Map<String, Any?>, key: String, usual: Double = 0.0): Double = (data[key] as? Number)?.toDouble() ?: usual

    private companion object {
        const val FILE = "holograms.yml"
        const val VERSION = 2
        const val USUAL_DISTANCE = 20
        const val THING = 0.5
        const val MIDDLE = 0.3
        const val ALL = "ALL"
        const val SOME = "PERMISSION_REQUIRED"
        const val MANUAL = "MANUAL"
        const val SOLID = 0xFF000000.toInt()
        const val NEARLY_SOLID = 0xC8000000.toInt()
    }
}

internal object FancyText {

    private class Open(val name: String, val written: String)

    private val placeholder = Regex("%[A-Za-z0-9]+_[^%\\s<>]*%")
    private val hex = Regex("&(#[a-fA-F0-9]{6})")
    private val spreadHex = Regex("&x((?:&[a-fA-F0-9]){6})")
    private val code = Regex("&([0-9a-fk-or])")
    private val names = mapOf(
        '0' to "black", '1' to "dark_blue", '2' to "dark_green", '3' to "dark_aqua", '4' to "dark_red", '5' to "dark_purple", '6' to "gold", '7' to "gray",
        '8' to "dark_gray", '9' to "blue", 'a' to "green", 'b' to "aqua", 'c' to "red", 'd' to "light_purple", 'e' to "yellow", 'f' to "white",
        'k' to "obfuscated", 'l' to "bold", 'm' to "strikethrough", 'n' to "underlined", 'o' to "italic", 'r' to RESET,
    )
    private val spreading = setOf("gradient", "rainbow", "transition", "pride")
    private val dead = setOf("click", "hover", "insert", "insertion")
    private val styles = TagResolver.resolver(
        StandardTags.color(),
        StandardTags.decorations(),
        StandardTags.gradient(),
        StandardTags.rainbow(),
        StandardTags.transition(),
        StandardTags.pride(),
        StandardTags.shadowColor(),
        StandardTags.font(),
    )

    fun lines(written: List<String>, left: MutableSet<String>): List<String> {
        val open = ArrayList<Open>()
        return written.flatMap { it.split('\n') }.map { line ->
            val text = tagged(line)
            val out = StringBuilder()
            if (text.isNotBlank()) {
                open.forEach { out.append(it.written) }
                if (open.any { it.name in spreading }) left += "a gradient over more than one line starts again on each line"
            }
            for (token in TokenParser.tokenize(text, true)) {
                val piece = token.get(text).toString()
                val name = piece.trim('<', '>', '/').substringBefore(':').lowercase()
                when {
                    token.type() == TokenType.TEXT -> Unit
                    name in dead -> {
                        left += "the click and hover tags in its text were left out"
                        continue
                    }
                    name == RESET -> open.clear()
                    token.type() == TokenType.OPEN_TAG && styles.has(name) -> open += Open(name, piece)
                    token.type() == TokenType.CLOSE_TAG -> open.indexOfLast { it.name == name }.let { if (it >= 0) open.subList(it, open.size).clear() }
                }
                out.append(piece)
            }
            out.toString()
        }
    }

    private fun tagged(line: String): String {
        val out = StringBuilder()
        var from = 0
        for (match in placeholder.findAll(line)) {
            out.append(codes(line.substring(from, match.range.first))).append(match.value)
            from = match.range.last + 1
        }
        return out.append(codes(line.substring(from))).toString()
    }

    private fun codes(text: String): String = text.replace('§', '&')
        .replace(hex) { "<$RESET><${it.groupValues[1]}>" }
        .replace(spreadHex) { "<$RESET><#${it.groupValues[1].replace("&", "")}>" }
        .replace(code) {
            val name = names.getValue(it.groupValues[1][0])
            if (it.groupValues[1][0] in "klmnor") "<$name>" else "<$RESET><$name>"
        }

    private const val RESET = "reset"
}
