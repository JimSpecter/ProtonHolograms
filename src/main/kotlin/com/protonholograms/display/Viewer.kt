package com.protonholograms.display

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class Viewer(private val grid: Grid, private val sender: Sender, private val range: Double, private val budget: Int, val personalizing: Boolean = false) {

    class Personal(val base: TextLine.Look, val key: String, val look: TextLine.Look)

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
    private val personal = ConcurrentHashMap<TextLine, Personal>()
    private val needed = ConcurrentHashMap.newKeySet<TextLine>()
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
        waiting = false
        if (world != shownWorld) {
            leaving.addAll(shown.keys)
            shown.clear()
            shownWorld = world
        }
        val keep = (range + MARGIN) * (range + MARGIN)
        personal.keys.removeIf { it.removed || it.place.world != world || it.distanceSquared(x, y, z) > keep }
        val iterator = shown.entries.iterator()
        while (iterator.hasNext()) {
            val (line, sent) = iterator.next()
            if (line.removed || line.place.world != world || line.distanceSquared(x, y, z) > keep) {
                leaving.add(line)
                iterator.remove()
            } else if ((lookFor(line) ?: sent.look) !== sent.look || line.place !== sent.place) {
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
            val look = lookFor(line) ?: sent.look
            val place = line.place
            if (look !== sent.look) sender.update(line, look)
            if (place !== sent.place) sender.teleport(line, place)
            shown[line] = Sent(look, place)
        }
        val updatesLeft = stale.size > updated
        stale.clear()
        grid.near(world, x, y, z, range, near)
        near.removeAll { it in shown || lookFor(it) == null }
        near.sortBy { it.distanceSquared(x, y, z) }
        val spawned = minOf(budget - updated, near.size)
        for (i in 0 until spawned) {
            val line = near[i]
            val look = lookFor(line) ?: continue
            val place = line.place
            sender.spawn(line, look, place)
            shown[line] = Sent(look, place)
        }
        if (updatesLeft || near.size > spawned) waiting = true
        near.clear()
        if (destroyed || updated > 0 || spawned > 0) sender.flush()
    }

    fun lookFor(line: TextLine): TextLine.Look? {
        val base = line.look
        if (!personalizing || base.template == null) return base
        val mine = personal[line]
        if (mine != null && mine.base === base) return mine.look
        needed.add(line)
        return null
    }

    fun personalOf(line: TextLine): Personal? = personal[line]

    fun personalize(line: TextLine, mine: Personal) {
        personal[line] = mine
        waiting = true
    }

    fun takeNeeded(into: MutableList<TextLine>) {
        val iterator = needed.iterator()
        while (iterator.hasNext()) {
            into.add(iterator.next())
            iterator.remove()
        }
    }

    fun personalLines(into: MutableList<TextLine>) {
        into.addAll(personal.keys)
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
