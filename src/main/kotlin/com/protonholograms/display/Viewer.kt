package com.protonholograms.display

import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class Viewer(private val grid: Grid, private val sender: Sender, private val range: Double, private val budget: Int) {

    interface Sender {
        fun ready(): Boolean
        fun spawn(line: TextLine, look: TextLine.Look, place: TextLine.Place)
        fun update(line: TextLine, look: TextLine.Look)
        fun teleport(line: TextLine, place: TextLine.Place)
        fun destroy(ids: IntArray)
        fun flush()
        fun later(task: Runnable)
    }

    private class Sent(val look: TextLine.Look, val place: TextLine.Place)

    private val shown = HashMap<TextLine, Sent>()
    private val leaving = ArrayList<TextLine>()
    private val stale = ArrayList<TextLine>()
    private val near = ArrayList<TextLine>()
    private val busy = AtomicBoolean()
    private val resets = AtomicInteger()
    private var shownWorld: String? = null
    private var configuring = false

    @Volatile
    private var waiting = false

    @Volatile
    var closed = false
        private set

    private var polledWorld: String? = null
    private var polledX = 0.0
    private var polledY = 0.0
    private var polledZ = 0.0
    private var polledVersion = -1
    private var polledResets = -1

    fun poll(world: String, x: Double, y: Double, z: Double) {
        if (closed || busy.get()) return
        val version = grid.version(world)
        val stamp = resets.get()
        val dx = x - polledX
        val dy = y - polledY
        val dz = z - polledZ
        val moved = world != polledWorld || dx * dx + dy * dy + dz * dz >= MOVE
        if (!moved && version == polledVersion && stamp == polledResets && !waiting) return
        polledWorld = world
        polledX = x
        polledY = y
        polledZ = z
        polledVersion = version
        polledResets = stamp
        busy.set(true)
        try {
            sender.later {
                try {
                    refresh(world, x, y, z, stamp)
                } finally {
                    busy.set(false)
                }
            }
        } catch (e: RuntimeException) {
            busy.set(false)
        }
    }

    @Synchronized
    fun refresh(world: String, x: Double, y: Double, z: Double, stamp: Int) {
        if (closed || resets.get() != stamp) return
        if (configuring || !sender.ready()) {
            waiting = true
            return
        }
        if (world != shownWorld) {
            leaving.addAll(shown.keys)
            shown.clear()
            shownWorld = world
        }
        val keep = (range + MARGIN) * (range + MARGIN)
        val iterator = shown.entries.iterator()
        while (iterator.hasNext()) {
            val (line, sent) = iterator.next()
            if (line.removed || line.place.world != world || line.distanceSquared(x, y, z) > keep) {
                leaving.add(line)
                iterator.remove()
            } else if (line.look !== sent.look || line.place !== sent.place) {
                stale.add(line)
            }
        }
        val destroyed = leaving.isNotEmpty()
        if (destroyed) {
            sender.destroy(IntArray(leaving.size) { leaving[it].entityId })
            leaving.clear()
        }
        stale.sortBy { it.distanceSquared(x, y, z) }
        val updated = minOf(budget, stale.size)
        for (i in 0 until updated) {
            val line = stale[i]
            val sent = shown.getValue(line)
            val look = line.look
            val place = line.place
            if (look !== sent.look) sender.update(line, look)
            if (place !== sent.place) sender.teleport(line, place)
            shown[line] = Sent(look, place)
        }
        val updatesLeft = stale.size > updated
        stale.clear()
        grid.near(world, x, y, z, range, near)
        near.removeAll { it in shown }
        near.sortBy { it.distanceSquared(x, y, z) }
        val spawned = minOf(budget - updated, near.size)
        for (i in 0 until spawned) {
            val line = near[i]
            val look = line.look
            val place = line.place
            sender.spawn(line, look, place)
            shown[line] = Sent(look, place)
        }
        waiting = updatesLeft || near.size > spawned
        near.clear()
        if (destroyed || updated > 0 || spawned > 0) sender.flush()
    }

    @Synchronized
    fun reset(configuration: Boolean) {
        leaving.addAll(shown.keys)
        shown.clear()
        shownWorld = null
        configuring = configuration
        resets.incrementAndGet()
    }

    @Synchronized
    fun close(clear: Boolean) {
        if (closed) return
        closed = true
        if (clear && !configuring && sender.ready()) {
            leaving.addAll(shown.keys)
            if (leaving.isNotEmpty()) {
                sender.destroy(IntArray(leaving.size) { leaving[it].entityId })
                sender.flush()
            }
        }
        shown.clear()
        leaving.clear()
    }

    private companion object {
        const val MARGIN = 8.0
        const val MOVE = 4.0
    }
}
