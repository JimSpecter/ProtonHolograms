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
        val cells = worlds.computeIfAbsent(line.world) { Cells() }
        synchronized(cells) {
            cells.chunks.merge(key(chunk(line.x), chunk(line.z)), arrayOf(line)) { old, new -> old + new }
            cells.version++
        }
    }

    fun remove(line: TextLine) {
        val cells = worlds[line.world] ?: return
        synchronized(cells) {
            cells.chunks.computeIfPresent(key(chunk(line.x), chunk(line.z))) { _, lines ->
                lines.filter { it !== line }.toTypedArray().takeIf { it.isNotEmpty() }
            }
            line.removed = true
            cells.version++
        }
    }

    fun changed(line: TextLine) {
        val cells = worlds[line.world] ?: return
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
                    if (it.distanceSquared(x, y, z) <= limit) into.add(it)
                }
            }
        }
    }

    private fun chunk(coordinate: Double): Int = floor(coordinate).toInt() shr 4

    private fun key(chunkX: Int, chunkZ: Int): Long = (chunkX.toLong() shl 32) or (chunkZ.toLong() and 0xFFFFFFFFL)
}
