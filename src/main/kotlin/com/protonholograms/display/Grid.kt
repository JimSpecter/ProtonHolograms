package com.protonholograms.display

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil
import kotlin.math.floor

class Grid {

    private class Cells {
        @Volatile
        var version = 0
        val chunks = ConcurrentHashMap<Long, Array<Part>>()
    }

    private val worlds = ConcurrentHashMap<String, Cells>()

    @Volatile
    var farthest = 0

    fun change(world: String, added: List<Part>, removed: List<Part>) {
        val cells = worlds.computeIfAbsent(world) { Cells() }
        synchronized(cells) {
            added.forEach { put(cells, it.place, it) }
            removed.forEach {
                drop(cells, it.place, it)
                it.removed = true
            }
            cells.version++
        }
    }

    fun move(parts: List<Part>, to: Part.Place) {
        val left = HashSet<Cells>()
        for (part in parts) {
            val from = part.place
            val old = worlds[from.world]
            if (old != null) {
                synchronized(old) { drop(old, from, part) }
                left += old
            }
            part.place = to
        }
        val cells = worlds.computeIfAbsent(to.world) { Cells() }
        synchronized(cells) {
            parts.forEach { put(cells, to, it) }
            cells.version++
        }
        for (old in left) if (old !== cells) synchronized(old) { old.version++ }
    }

    fun version(world: String): Int = worlds[world]?.version ?: 0

    fun near(world: String, x: Double, y: Double, z: Double, range: Double, into: MutableList<Part>) {
        val cells = worlds[world] ?: return
        val reach = ceil(range / 16).toInt()
        val centerX = chunk(x)
        val centerZ = chunk(z)
        val limit = range * range
        for (dx in -reach..reach) {
            for (dz in -reach..reach) {
                cells.chunks[key(centerX + dx, centerZ + dz)]?.forEach {
                    if (it.place.world == world && it.distanceSquared(x, y, z) <= limit) into.add(it)
                }
            }
        }
    }

    private fun put(cells: Cells, place: Part.Place, part: Part) {
        cells.chunks.merge(keyOf(place), arrayOf(part)) { before, added -> before + added }
    }

    private fun drop(cells: Cells, place: Part.Place, part: Part) {
        cells.chunks.computeIfPresent(keyOf(place)) { _, parts ->
            parts.filter { it !== part }.toTypedArray().takeIf { it.isNotEmpty() }
        }
    }

    private fun keyOf(place: Part.Place): Long = key(chunk(place.x), chunk(place.z))

    private fun chunk(coordinate: Double): Int = floor(coordinate).toInt() shr 4

    private fun key(chunkX: Int, chunkZ: Int): Long = (chunkX.toLong() shl 32) or (chunkZ.toLong() and 0xFFFFFFFFL)
}
