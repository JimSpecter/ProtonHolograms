package com.protonholograms.display

class Hologram(
    name: String,
    world: String,
    x: Double,
    y: Double,
    z: Double,
    pages: Pages,
    style: Style = Style(),
    yaw: Float = 0f,
) {

    @Volatile
    var name = name

    @Volatile
    var pages = pages

    @Volatile
    var style = style

    @Volatile
    var place = Part.Place(world, x, y, z, yaw)

    val board = Board()

    var parts: List<Part> = emptyList()

    val world get() = place.world
    val x get() = place.x
    val y get() = place.y
    val z get() = place.z
}
