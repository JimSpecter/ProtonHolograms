package com.protonholograms.imports

import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer

object LegacyText {

    private val hex = Regex("[{<]?(?:&?#)([0-9A-Fa-f]{6})[>}]?")
    private val bungeeHex = Regex("&x((?:&[0-9A-Fa-f]){6})")
    private val legacy = LegacyComponentSerializer.builder().character('&').hexCharacter('#').hexColors().build()
    private val miniMessage = MiniMessage.miniMessage()

    fun toMiniMessage(text: String): String {
        val codes = text.replace('§', '&')
            .replace(bungeeHex) { "&#" + it.groupValues[1].replace("&", "") }
            .replace(hex) { "&#" + it.groupValues[1] }
        return miniMessage.serialize(legacy.deserialize(codes).compact())
    }
}
