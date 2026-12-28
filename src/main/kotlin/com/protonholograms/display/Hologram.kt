package com.protonholograms.display

class Hologram(
    name: String,
    world: String,
    x: Double,
    y: Double,
    z: Double,
    lines: List<String>,
    style: Style = Style(),
    yaw: Float = 0f,
) {

    @Volatile
    var name = name

    @Volatile
    var lines = lines

    @Volatile
    var style = style

    @Volatile
    var place = Part.Place(world, x, y, z, yaw)

    val world get() = place.world
    val x get() = place.x
    val y get() = place.y
    val z get() = place.z

    val line by lazy {
        val at = this.place
        Part.Look.of(this.lines, this.style).let { Part(at.world, at.x, at.y, at.z, it.text, style = it.style, yaw = at.yaw, template = it.template) }
    }
}
