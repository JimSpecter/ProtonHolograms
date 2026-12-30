package com.protonholograms.imports

import com.protonholograms.display.PlaceholderText

internal class OldItems(private val things: OldThings, private val left: MutableSet<String>) {

    fun line(word: String, glint: Boolean, data: String?, owner: String = ""): String? {
        if (PlaceholderText.names(word).isNotEmpty()) {
            left += "an item whose type comes from a placeholder needs a name like diamond_sword from it"
            return "<item:$word>"
        }
        val type = word.substringBefore(':')
        if ("HEAD" in type.uppercase() || "SKULL" in type.uppercase()) {
            val skin = owner.ifEmpty { data?.let { texture.find(it) ?: named.find(it) }?.groupValues?.get(1).orEmpty() }
            if (headOwner.matches(skin)) return "<head:$skin>"
            if (skin.isNotEmpty()) {
                left += "the skin of a head was left out"
                return "<item:player_head>"
            }
        }
        val model = data?.let(modelData::find)?.groupValues?.get(1)?.toDoubleOrNull()?.toInt()
        val item = things.item(type, word.substringAfter(':', "").toIntOrNull() ?: 0, glint, model)
        if (item == null) {
            left += "the item $type was left out, because this server does not know it"
            return null
        }
        if (!item.whole || data != null && data.replace(modelData, "").any(Char::isLetterOrDigit)) left += "the extra data of its $type was left out"
        return "<item:${item.written}>"
    }

    private companion object {
        val modelData = Regex("\"?CustomModelData\"?\\s*:\\s*([0-9.]+)[a-zA-Z]?")
        val texture = Regex("Value\"?\\s*:\\s*\"(eyJ[A-Za-z0-9+/=]+)\"")
        val named = Regex("SkullOwner\"?\\s*:\\s*\"?([A-Za-z0-9_]{1,16})\"?\\s*[,}]?")
        val headOwner = Regex("(?!HEADDATABASE_)[.A-Za-z0-9_]{1,17}|eyJ[A-Za-z0-9+/=]+|[^\\s()]*(%[^%\\s<>]+%|\\{player})[^\\s()]*")
    }
}
