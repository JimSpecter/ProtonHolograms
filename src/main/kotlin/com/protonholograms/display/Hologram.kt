package com.protonholograms.display

import net.kyori.adventure.text.minimessage.MiniMessage

class Hologram(val name: String, val world: String, val x: Double, val y: Double, val z: Double, val text: String) {

    val line = TextLine(world, x, y, z, MiniMessage.miniMessage().deserialize(text))
}
