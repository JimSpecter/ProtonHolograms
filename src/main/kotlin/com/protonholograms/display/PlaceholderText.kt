package com.protonholograms.display

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.Context
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.minimessage.tag.Tag
import net.kyori.adventure.text.minimessage.tag.resolver.ArgumentQueue
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver
import net.kyori.adventure.text.minimessage.tag.standard.StandardTags
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import java.util.function.Supplier

object PlaceholderText {

    private const val VALUE = "ph"
    private const val START = '\uFDD0'
    private const val END = '\uFDD1'

    private val placeholder = Regex("%[^%\\s<>]+%")
    private val legacy = LegacyComponentSerializer.builder().character('§').hexColors().useUnusualXRepeatedCharacterHexFormat().build()
    private val miniMessage = MiniMessage.builder().tags(TagResolver.empty()).build()
    private val translations = setOf("lang", "translate", "tr")
    private val translationsWithFallback = setOf("lang_or", "translate_or", "tr_or")
    private val tags = TagResolver.resolver(
        StandardTags.color(),
        StandardTags.decorations(),
        StandardTags.gradient(),
        StandardTags.rainbow(),
        StandardTags.transition(),
        StandardTags.pride(),
        StandardTags.shadowColor(),
        StandardTags.font(),
        StandardTags.reset(),
        StandardTags.newline(),
        StandardTags.keybind(),
        StandardTags.translatable(),
        StandardTags.translatableFallback(),
    )

    fun names(text: String): List<String> = placeholder.findAll(text).map { it.value }.toList()

    fun fill(text: String, values: List<String>): Component {
        val names = names(text)
        val room = (HologramText.MAX_PART_BYTES - HologramText.encodedLength(text)).coerceAtLeast(0) / names.size.coerceAtLeast(1)
        val filled = names.zip(values).associate { (name, value) -> name to cut(value, room) }
        return try {
            build(text, Filler(filled, true))
        } catch (e: RuntimeException) {
            build(text, Filler(filled, false))
        }
    }

    private fun build(text: String, filler: Filler): Component = miniMessage.deserialize(filler.mark(text), filler)

    private fun cut(value: String, bytes: Int): String {
        if (HologramText.encodedLength(value) <= bytes) return value
        var used = 0
        return value.takeWhile {
            used += HologramText.encodedLength(it)
            used <= bytes
        }
    }

    private class Filler(private val values: Map<String, String>, private val insideTags: Boolean) : TagResolver {

        private val names = values.keys.toList()

        fun mark(text: String): String {
            var at = 0
            val outsideTags = miniMessage.stripTags(placeholder.replace(text) { "$START${at++}$END" }, tags)
            at = 0
            return placeholder.replace(text) {
                val index = names.indexOf(it.value)
                if ("$START${at++}$END" in outsideTags && index >= 0) "<$VALUE:$START$index>" else it.value
            }
        }

        override fun has(name: String): Boolean = name == VALUE || tags.has(name)

        override fun resolve(name: String, arguments: ArgumentQueue, ctx: Context): Tag? {
            if (name != VALUE) return tags.resolve(name, Arguments(arguments) { at, text -> argument(name, at, text) }, ctx)
            val mark = arguments.peek()?.value().orEmpty()
            if (!mark.startsWith(START)) return null
            return Tag.selfClosingInserting(legacy.deserialize(values.getValue(names[mark.drop(1).toInt()])))
        }

        private fun argument(tag: String, at: Int, text: String): String {
            val firstParsed = when (tag) {
                in translations -> 1
                in translationsWithFallback -> 2
                else -> Int.MAX_VALUE
            }
            return when {
                at >= firstParsed -> mark(text)
                insideTags -> placeholder.replace(text) { values[it.value] ?: it.value }
                else -> text
            }
        }
    }

    private class Arguments(private val from: ArgumentQueue, private val fill: (Int, String) -> String) : ArgumentQueue {

        private var at = 0

        override fun pop(): Tag.Argument = filled(from.pop(), at++)

        override fun popOr(errorMessage: String): Tag.Argument = filled(from.popOr(errorMessage), at++)

        override fun popOr(errorMessage: Supplier<String>): Tag.Argument = filled(from.popOr(errorMessage), at++)

        override fun peek(): Tag.Argument? = from.peek()?.let { filled(it, at) }

        override fun hasNext(): Boolean = from.hasNext()

        override fun reset() {
            at = 0
            from.reset()
        }

        private fun filled(argument: Tag.Argument, at: Int): Tag.Argument {
            val value = fill(at, argument.value())
            return Tag.Argument { value }
        }
    }
}
