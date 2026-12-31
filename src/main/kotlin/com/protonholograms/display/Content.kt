package com.protonholograms.display

import com.github.retrooper.packetevents.protocol.item.ItemStack
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent

interface Content {

    val height: Float get() = THING + 2 * GAP

    data class Text(val text: Component) : Content {
        override val height = (1 + rows(text)) * ROW

        private fun rows(component: Component): Int =
            ((component as? TextComponent)?.content()?.count { it == '\n' } ?: 0) + component.children().sumOf(::rows)
    }

    data class Item(val item: ItemStack) : Content {
        val skull = item.type.name.key.let { it.endsWith("_head") || it.endsWith("_skull") }
    }

    data class Block(val state: Int, val item: ItemStack? = null) : Content

    companion object {
        const val ROW = 0.25f
        const val THING = 0.5f
        const val GAP = 0.05f
    }
}
