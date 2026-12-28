package com.protonholograms.display

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.TranslatableComponent

class PartSize(val width: Float, val height: Float) {

    fun scaled(by: Float): PartSize = if (by == 1f) this else PartSize(width * by, height * by)

    companion object {
        const val NEVER_WRAP = 1_000_000
        private const val PIXEL = 0.025f
        private const val LINE_HEIGHT = 10
        private const val GLYPH = 10
        private const val UNKNOWN = 48
        private val NONE = PartSize(0f, 0f)

        fun of(text: Component): PartSize {
            val plain = StringBuilder()
            if (!collect(text, plain)) return NONE
            val lines = plain.split('\n')
            val textWidth = (lines.maxOf { it.length } * GLYPH + 2) * PIXEL
            val textHeight = (lines.size * LINE_HEIGHT + 1) * PIXEL
            return PartSize(textWidth + 2 * textHeight, textHeight)
        }

        private fun collect(component: Component, into: StringBuilder): Boolean {
            val font = component.style().font()
            if (font != null && font.asString() != "minecraft:default") return false
            when (component) {
                is TextComponent -> into.append(component.content())
                is TranslatableComponent -> return false
                else -> into.append("x".repeat(UNKNOWN))
            }
            return component.children().all { collect(it, into) }
        }
    }
}
