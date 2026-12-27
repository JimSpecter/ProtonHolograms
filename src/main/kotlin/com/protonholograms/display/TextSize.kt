package com.protonholograms.display

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

class TextSize(val width: Float, val height: Float) {

    fun scaled(by: Float): TextSize = if (by == 1f) this else TextSize(width * by, height * by)

    companion object {
        private const val PIXEL = 0.025f
        private const val LINE_WIDTH = 200
        private const val LINE_HEIGHT = 10
        private const val GLYPH = 10
        private const val FILLED = 100
        private const val UNKNOWN = 48
        private val NONE = TextSize(0f, 0f)

        fun of(text: Component): TextSize {
            val plain = StringBuilder()
            if (!collect(text, plain)) return NONE
            var lines = 0
            var widest = 0
            for (line in plain.split('\n')) {
                val pixels = line.length * GLYPH
                lines += max(1, ceil(pixels / FILLED.toDouble()).toInt())
                widest = max(widest, min(LINE_WIDTH, pixels))
            }
            val textWidth = (widest + 2) * PIXEL
            val textHeight = (lines * LINE_HEIGHT + 1) * PIXEL
            return TextSize(textWidth + 2 * textHeight, textHeight)
        }

        private fun collect(component: Component, into: StringBuilder): Boolean {
            val font = component.style().font()
            if (font != null && font.asString() != "minecraft:default") return false
            when (component) {
                is TextComponent -> into.append(component.content())
                else -> into.append("x".repeat(UNKNOWN))
            }
            return component.children().all { collect(it, into) }
        }
    }
}
