package com.protonholograms.display

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.NBTComponent
import net.kyori.adventure.text.ObjectComponent
import net.kyori.adventure.text.ScoreComponent
import net.kyori.adventure.text.SelectorComponent
import net.kyori.adventure.text.TranslatableComponent
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.`object`.PlayerHeadObjectContents

object HologramText {

    private val miniMessage = MiniMessage.miniMessage()
    private val order = listOf("click", "hover", "insert", "selector", "score", "nbt", "head", "sprite")

    fun parse(text: String): Component = miniMessage.deserialize(text)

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
            is TranslatableComponent -> component.arguments().forEach { argument ->
                (argument.value() as? Component)?.let { collect(it, found) }
            }
        }
        component.children().forEach { collect(it, found) }
    }
}
