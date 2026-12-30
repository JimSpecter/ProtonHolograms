package com.protonholograms.imports

import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer

object LegacyText {

    private const val START = '\uFDD2'
    private const val END = '\uFDD3'

    private val placeholder = Regex("%[A-Za-z0-9]+_[^%\\s<>]*%")
    private val held = Regex("$START(\\d+)$END")
    private val bareHex = Regex("[{<]#([0-9A-Fa-f]{6})[>}]|&?#([0-9A-Fa-f]{6})")
    private val spreadHex = Regex("&[xX]((?:&[0-9A-Fa-f]){6})")
    private val legacy = LegacyComponentSerializer.builder().character('&').hexCharacter('#').hexColors().build()
    private val open = MiniMessage.miniMessage()
    private val closed = MiniMessage.builder().strict(true).build()

    fun toMiniMessage(text: String, bare: Boolean = false, close: Boolean = false): String {
        val names = ArrayList<String>()
        var codes = placeholder.replace(text) { "$START${names.size}$END".also { _ -> names += it.value } }
            .replace('§', '&')
            .replace(spreadHex) { "&#" + it.groupValues[1].replace("&", "") }
        if (bare) codes = codes.replace(bareHex) { "&#" + it.groupValues[1] + it.groupValues[2] }
        val written = (if (close) closed else open).serialize(legacy.deserialize(codes).compact())
        return held.replace(written) { names[it.groupValues[1].toInt()] }
    }
}
