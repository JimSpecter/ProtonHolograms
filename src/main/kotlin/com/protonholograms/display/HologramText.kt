package com.protonholograms.display

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.KeybindComponent
import net.kyori.adventure.text.NBTComponent
import net.kyori.adventure.text.ObjectComponent
import net.kyori.adventure.text.ScoreComponent
import net.kyori.adventure.text.SelectorComponent
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.TranslatableComponent
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.`object`.PlayerHeadObjectContents

object HologramText {

    sealed interface Refusal {
        class Unsupported(val tags: List<String>) : Refusal
        object Blank : Refusal
        class TooLong(val bytes: Int) : Refusal
        object TooDeep : Refusal
        class Unreadable(val reason: String) : Refusal
    }

    const val MAX_PART_BYTES = 65535
    const val MAX_DEPTH = 200

    private val miniMessage = MiniMessage.miniMessage()
    private val asWritten = MiniMessage.builder().postProcessor { it }.build()
    private val order = listOf("click", "hover", "insert", "selector", "score", "nbt", "head", "sprite")

    fun parse(text: String): Component = miniMessage.deserialize(text)

    fun refusal(text: String): Refusal? = try {
        if (tooDeep(text)) Refusal.TooDeep else refusal(parse(text))
    } catch (e: StackOverflowError) {
        Refusal.TooDeep
    } catch (e: RuntimeException) {
        Refusal.Unreadable(if ('§' in text) "it uses the § sign, and colours are written as tags like <red>" else "one of its tags has a value that does not work, ${e.message}")
    }

    fun refusal(component: Component): Refusal? {
        val tags = unsupported(component)
        if (tags.isNotEmpty()) return Refusal.Unsupported(tags)
        val longest = longestPart(component)
        if (longest > MAX_PART_BYTES) return Refusal.TooLong(longest)
        if (!visible(component)) return Refusal.Blank
        return null
    }

    fun unsupported(text: String): List<String> = unsupported(parse(text))

    fun unsupported(component: Component): List<String> {
        val found = HashSet<String>()
        collect(component, found)
        return order.filter { it in found }
    }

    fun describe(tags: List<String>): String = when (tags.size) {
        1 -> "the ${tags[0]} tag"
        else -> "the ${tags.dropLast(1).joinToString(", ")} and ${tags.last()} tags"
    }

    fun encodedLength(text: String): Int = text.sumOf { encodedLength(it) }

    fun encodedLength(c: Char): Int = when {
        c.code in 1..0x7F -> 1
        c.code <= 0x7FF -> 2
        else -> 3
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
            is TranslatableComponent -> arguments(component).forEach { collect(it, found) }
        }
        component.children().forEach { collect(it, found) }
    }

    private fun longestPart(component: Component): Int {
        val own = listOfNotNull(
            (component as? TextComponent)?.content(),
            (component as? TranslatableComponent)?.key(),
            (component as? TranslatableComponent)?.fallback(),
            (component as? KeybindComponent)?.keybind(),
            component.style().font()?.asString(),
        ).maxOfOrNull(::encodedLength) ?: 0
        val nested = (component as? TranslatableComponent)?.let(::arguments).orEmpty() + component.children()
        return maxOf(own, nested.maxOfOrNull(::longestPart) ?: 0)
    }

    private fun tooDeep(text: String): Boolean = text.count { it == '<' } > MAX_DEPTH && depth(asWritten.deserialize(text)) > MAX_DEPTH

    private fun depth(component: Component): Int {
        val nested = (component as? TranslatableComponent)?.let(::arguments).orEmpty() + component.children()
        return 1 + (nested.maxOfOrNull(::depth) ?: 0)
    }

    private fun visible(component: Component): Boolean = when {
        component is TextComponent && component.content().isNotBlank() -> true
        component is TranslatableComponent || component is KeybindComponent -> true
        else -> component.children().any(::visible)
    }

    private fun arguments(component: TranslatableComponent): List<Component> =
        component.arguments().mapNotNull { it.value() as? Component }
}
