package com.protonholograms.display

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil
import kotlin.math.floor

class Grid {

    private class Cells {
        @Volatile
        var version = 0
        val chunks = ConcurrentHashMap<Long, Array<TextLine>>()
    }

    private val worlds = ConcurrentHashMap<String, Cells>()

    fun add(line: TextLine) {
        val place = line.place
        val cells = worlds.computeIfAbsent(place.world) { Cells() }
        synchronized(cells) {
            cells.chunks.merge(keyOf(place), arrayOf(line)) { old, new -> old + new }
            cells.version++
        }
    }

    fun remove(line: TextLine) {
        val place = line.place
        val cells = worlds[place.world] ?: return
        synchronized(cells) {
            drop(cells, place, line)
            line.removed = true
            cells.version++
        }
    }

    fun move(line: TextLine, to: TextLine.Place) {
        val from = line.place
        val old = worlds[from.world]
        if (old != null) synchronized(old) { drop(old, from, line) }
        line.place = to
        val cells = worlds.computeIfAbsent(to.world) { Cells() }
        synchronized(cells) {
            cells.chunks.merge(keyOf(to), arrayOf(line)) { before, added -> before + added }
            cells.version++
        }
        if (old != null && old !== cells) synchronized(old) { old.version++ }
    }

    fun changed(line: TextLine) {
        val cells = worlds[line.place.world] ?: return
        synchronized(cells) {
            cells.version++
        }
    }

    fun version(world: String): Int = worlds[world]?.version ?: 0

    fun near(world: String, x: Double, y: Double, z: Double, range: Double, into: MutableList<TextLine>) {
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

    private fun drop(cells: Cells, place: TextLine.Place, line: TextLine) {
        cells.chunks.computeIfPresent(keyOf(place)) { _, lines ->
            lines.filter { it !== line }.toTypedArray().takeIf { it.isNotEmpty() }
        }
    }

    private fun keyOf(place: TextLine.Place): Long = key(chunk(place.x), chunk(place.z))

    private fun chunk(coordinate: Double): Int = floor(coordinate).toInt() shr 4

    private fun key(chunkX: Int, chunkZ: Int): Long = (chunkX.toLong() shl 32) or (chunkZ.toLong() and 0xFFFFFFFFL)
}
