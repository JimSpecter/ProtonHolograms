package com.protonholograms.display

class Hologram(name: String, world: String, x: Double, y: Double, z: Double, text: String) {

    @Volatile
    var name = name

    @Volatile
    var text = text

    @Volatile
    var place = TextLine.Place(world, x, y, z)

    val world get() = place.world
    val x get() = place.x
    val y get() = place.y
    val z get() = place.z

    val line by lazy {
        val at = this.place
        TextLine(at.world, at.x, at.y, at.z, HologramText.parse(this.text))
    }
}
