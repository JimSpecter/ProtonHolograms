package com.protonholograms.display

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.TranslatableComponent

class PartSize(val width: Float, val height: Float) {

    fun scaled(by: Float): PartSize = if (by == 1f) this else PartSize(width * by, height * by)

    companion object {
        const val NEVER_WRAP = 1_000_000
        private const val PIXEL = 0.025f
        private const val GLYPH = 10
        private const val USUAL_GLYPH = 6
        private const val UNKNOWN_WIDTH = 3f
        private const val UNKNOWN = 48
        private const val CORNER_TO_CORNER = 2f
        private val NONE = PartSize(0f, 0f)

        fun of(content: Content, base: Float): PartSize {
            val width = if (content is Content.Text) widthOf(content.text, GLYPH) ?: return NONE else Content.THING * CORNER_TO_CORNER
            val top = base + content.height + PIXEL
            return PartSize(width + 2 * top, top)
        }

        fun halfWidth(content: Content): Float =
            (if (content is Content.Text) widthOf(content.text, USUAL_GLYPH) ?: UNKNOWN_WIDTH else Content.THING) / 2

        private fun widthOf(text: Component, glyph: Int): Float? {
            val plain = StringBuilder()
            if (!collect(text, plain)) return null
            return (plain.split('\n').maxOf { it.length } * glyph + 2) * PIXEL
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
