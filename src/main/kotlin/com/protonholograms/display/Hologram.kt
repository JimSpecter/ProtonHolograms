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

    var parts: List<Part> = emptyList()

    val world get() = place.world
    val x get() = place.x
    val y get() = place.y
    val z get() = place.z
}
