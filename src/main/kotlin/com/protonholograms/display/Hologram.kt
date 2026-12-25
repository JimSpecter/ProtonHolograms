package com.protonholograms.display

import java.util.concurrent.atomic.AtomicBoolean

class Hologram(val name: String, val world: String, val x: Double, val y: Double, val z: Double, text: String) {

    @Volatile
    var text = text

    val line by lazy { TextLine(world, x, y, z, HologramText.parse(this.text)) }

    @Volatile
    var placed = false

    val busy = AtomicBoolean()
}
