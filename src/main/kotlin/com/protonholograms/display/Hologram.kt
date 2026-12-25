package com.protonholograms.display

import net.kyori.adventure.text.minimessage.MiniMessage
import java.util.concurrent.atomic.AtomicBoolean

class Hologram(val name: String, val world: String, val x: Double, val y: Double, val z: Double, text: String) {

    @Volatile
    var text = text

    val line by lazy { TextLine(world, x, y, z, MiniMessage.miniMessage().deserialize(this.text)) }

    @Volatile
    var placed = false

    val busy = AtomicBoolean()
}
