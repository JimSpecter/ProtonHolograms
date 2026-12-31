package com.protonholograms.display

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.KeybindComponent
import net.kyori.adventure.text.NBTComponent
import net.kyori.adventure.text.ObjectComponent
import net.kyori.adventure.text.ScoreComponent
import net.kyori.adventure.text.SelectorComponent
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.TranslatableComponent
import net.kyori.adventure.text.format.Style as TextStyle
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.`object`.PlayerHeadObjectContents
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer

object HologramText {

    sealed interface Refusal {
        class Unsupported(val tags: List<String>) : Refusal
        object Blank : Refusal
        class TooLong(val bytes: Int) : Refusal
        object TooDeep : Refusal
        object TooBig : Refusal
        class Unreadable(val reason: String) : Refusal
        class Unusable(val reason: String) : Refusal
    }

    class Refused(val line: Int?, val refusal: Refusal, val page: Int = 1)

    const val MAX_PART_BYTES = 65535
    const val MAX_DEPTH = 200
    private const val MAX_CHARACTERS = 250_000
    private const val MAX_PIECE_CHARACTERS = 256

    private val miniMessage = MiniMessage.miniMessage()
    private val asWritten = MiniMessage.builder().postProcessor { it }.build()
    private val order = listOf("click", "hover", "insert", "selector", "score", "nbt", "head", "sprite")

    fun parse(line: String): Component = miniMessage.deserialize(line)

    fun parse(lines: List<String>): Component = join(lines.map(::parse))

    fun join(lines: List<Component>): Component {
        if (lines.size == 1) return lines[0]
        val joined = Component.text()
        lines.forEachIndexed { at, line ->
            if (at > 0) joined.append(Component.newline())
            joined.append(line)
        }
        return joined.build()
    }

    fun refused(lines: List<String>): Refused? {
        val read = ArrayList<Component>(lines.size)
        lines.forEachIndexed { at, line ->
            val refusal = try {
                if (tooDeep(line)) Refusal.TooDeep else problem(parse(line).also(read::add))
            } catch (e: StackOverflowError) {
                Refusal.TooDeep
            } catch (e: RuntimeException) {
                Refusal.Unreadable(if ('§' in line) "it uses the § sign, and colours are written as tags like <red>" else "one of its tags has a value that does not work, ${e.message}")
            }
            if (refusal != null) return Refused(at + 1, refusal)
        }
        val whole = join(read)
        return when {
            tooBig(whole) -> Refused(null, Refusal.TooBig)
            !visible(whole) -> Refused(null, Refusal.Blank)
            else -> null
        }
    }

    fun refusal(text: String): Refusal? = refused(listOf(text))?.refusal

    fun problem(line: Component): Refusal? {
        val tags = unsupported(line)
        if (tags.isNotEmpty()) return Refusal.Unsupported(tags)
        if (depth(line) > MAX_DEPTH) return Refusal.TooDeep
        val longest = longestPart(line)
        if (longest > MAX_PART_BYTES) return Refusal.TooLong(longest)
        return null
    }

    fun tooBig(whole: Component): Boolean =
        roughSize(whole) > MAX_CHARACTERS && GsonComponentSerializer.gson().serialize(whole).length > MAX_CHARACTERS

    fun unsupported(text: String): List<String> = unsupported(parse(text))

    fun unsupported(component: Component): List<String> {
        val found = HashSet<String>()
        collect(component, found)
        return order.filter { it in found }
    }

    fun rows(text: Component): List<Component> {
        val rows = arrayListOf(Component.text())
        fun add(part: Component, around: TextStyle) {
            val style = part.style().merge(around, TextStyle.Merge.Strategy.IF_ABSENT_ON_TARGET)
            if (part is TextComponent) {
                part.content().split('\n').forEachIndexed { at, piece ->
                    if (at > 0) rows += Component.text()
                    if (piece.isNotEmpty()) rows.last().append(Component.text(piece, style))
                }
            } else {
                rows.last().append(part.children(emptyList()).style(style))
            }
            part.children().forEach { add(it, style) }
        }
        add(text, TextStyle.empty())
        return rows.map { it.build().compact() }
    }

    fun blank(row: Component): Boolean = row.children().isEmpty() && row is TextComponent && row.content().isBlank()

    fun explain(refused: Refused, pages: Pages): String {
        val line = if (refused.line == null || pages.all[refused.page - 1].size == 1) "text" else "line ${refused.line}"
        val part = if (pages.size == 1) "its $line" else "the $line of its page ${refused.page}"
        return when (val refusal = refused.refusal) {
            is Refusal.Unsupported -> "$part uses ${describe(refusal.tags)}, which holograms cannot use"
            is Refusal.TooLong -> "one part of $part is ${refusal.bytes} bytes and the game allows $MAX_PART_BYTES"
            is Refusal.Unreadable -> "$part cannot be read, ${refusal.reason}"
            is Refusal.Unusable -> "$part cannot be used, ${refusal.reason}"
            Refusal.TooDeep -> "$part has more than $MAX_DEPTH tags inside each other, which can disconnect players"
            Refusal.TooBig -> "$part is more than the game can receive at once"
            Refusal.Blank -> "$part is empty"
        }
    }

    fun describe(tags: List<String>): String = when (tags.size) {
        1 -> "the ${tags[0]} tag"
        else -> "the ${tags.dropLast(1).joinToString(", ")} and ${tags.last()} tags"
    }

    fun encodedLength(text: String): Int = text.sumOf { c ->
        when {
            c.code in 1..0x7F -> 1
            c.code <= 0x7FF -> 2
            else -> 3
        }
    }

    private fun collect(component: Component, found: MutableSet<String>) {
        val style = component.style()
        if (style.clickEvent() != null) found += "click"
        if (style.hoverEvent() != null) found += "hover"
        if (style.insertion() != null) found += "insert"
        when (component) {
            is SelectorComponent -> found += "selector"
            is ScoreComponent -> found += "score"
            is NBTComponent<*, *> -> found += "nbt"
            is ObjectComponent -> found += if (component.contents() is PlayerHeadObjectContents) "head" else "sprite"
        }
        nested(component).forEach { collect(it, found) }
    }

    private fun longestPart(component: Component): Int =
        maxOf(strings(component).maxOfOrNull(::encodedLength) ?: 0, nested(component).maxOfOrNull(::longestPart) ?: 0)

    private fun roughSize(component: Component): Long =
        MAX_PIECE_CHARACTERS + 6L * strings(component).sumOf { it.length } + nested(component).sumOf(::roughSize)

    private fun strings(component: Component): List<String> = listOfNotNull(
        (component as? TextComponent)?.content(),
        (component as? TranslatableComponent)?.key(),
        (component as? TranslatableComponent)?.fallback(),
        (component as? KeybindComponent)?.keybind(),
        component.style().font()?.asString(),
    )

    private fun tooDeep(line: String): Boolean = line.count { it == '<' } > MAX_DEPTH && depth(asWritten.deserialize(line)) > MAX_DEPTH

    private fun depth(component: Component): Int = 1 + (nested(component).maxOfOrNull(::depth) ?: 0)

    private fun visible(component: Component): Boolean = when {
        component is TextComponent && component.content().isNotBlank() -> true
        component is TranslatableComponent || component is KeybindComponent -> true
        else -> component.children().any(::visible)
    }

    private fun nested(component: Component): List<Component> =
        if (component is TranslatableComponent) component.arguments().mapNotNull { it.value() as? Component } + component.children() else component.children()
}
