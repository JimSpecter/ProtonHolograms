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

    const val PLAYER = "{player}"
    private const val MAX_VALUE = 2048
    private const val VALUE = "ph"
    private const val START = '\uFDD0'
    private const val END = '\uFDD1'

    private val placeholder = Regex("%[^%\\s<>]+%|\\{player}")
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

    fun names(line: String): List<String> = placeholder.findAll(line).map { it.value }.toList()

    fun names(lines: List<String>): List<String> = lines.flatMap(::names)

    fun fill(lines: List<String>, values: List<String>): Component {
        val left = values.iterator()
        val whole = HologramText.join(lines.map { line -> fill(line, names(line).associateWith { oneRow(left.next()) }) })
        return if (HologramText.tooBig(whole)) HologramText.parse(lines) else whole
    }

    fun insert(written: String, values: List<String>): String {
        val left = values.iterator()
        return placeholder.replace(written) { if (left.hasNext()) oneRow(left.next()) else it.value }
    }

    fun each(written: String, value: (String) -> String): String = placeholder.replace(written) { value(it.value) }

    private fun oneRow(value: String): String = value.take(MAX_VALUE).replace('\n', ' ')

    private fun fill(line: String, values: Map<String, String>): Component {
        if (values.isEmpty()) return HologramText.parse(line)
        return build(line, Filler(values, true)) ?: build(line, Filler(values, false)) ?: HologramText.parse(line)
    }

    private fun build(line: String, filler: Filler): Component? = try {
        miniMessage.deserialize(filler.mark(line), filler).takeIf { HologramText.problem(it) == null }
    } catch (e: RuntimeException) {
        null
    } catch (e: StackOverflowError) {
        null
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
