package com.protonholograms.display

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class Viewer(private val grid: Grid, private val sender: Sender, private val range: Double, private val budget: Int) {

    class Personal(val base: Part.Look, val key: String, val look: Part.Look)

    interface Sender {
        fun ready(): Boolean
        fun spawn(part: Part, look: Part.Look, place: Part.Place)
        fun update(part: Part, look: Part.Look)
        fun teleport(part: Part, place: Part.Place)
        fun destroy(ids: IntArray)
        fun flush()
        fun later(task: Runnable)
    }

    private class Sent(val look: Part.Look, val place: Part.Place)

    private val shown = HashMap<Part, Sent>()
    private val personal = ConcurrentHashMap<Part, Personal>()
    private val needed = ConcurrentHashMap.newKeySet<Part>()
    private val leaving = ArrayList<Part>()
    private val stale = ArrayList<Part>()
    private val near = ArrayList<Part>()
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
            val (part, sent) = iterator.next()
            if (part.removed || part.place.world != world || part.distanceSquared(x, y, z) > keep) {
                leaving.add(part)
                iterator.remove()
            } else if ((lookFor(part) ?: sent.look) !== sent.look || part.place !== sent.place) {
                stale.add(part)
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
            val part = stale[i]
            val sent = shown.getValue(part)
            val look = lookFor(part) ?: sent.look
            val place = part.place
            if (look !== sent.look) sender.update(part, look)
            if (place !== sent.place) sender.teleport(part, place)
            shown[part] = Sent(look, place)
        }
        val updatesLeft = stale.size > updated
        stale.clear()
        grid.near(world, x, y, z, range, near)
        near.removeAll { it in shown || lookFor(it) == null }
        near.sortBy { it.distanceSquared(x, y, z) }
        val spawned = minOf(budget - updated, near.size)
        for (i in 0 until spawned) {
            val part = near[i]
            val look = lookFor(part) ?: continue
            val place = part.place
            sender.spawn(part, look, place)
            shown[part] = Sent(look, place)
        }
        if (updatesLeft || near.size > spawned) waiting = true
        near.clear()
        if (destroyed || updated > 0 || spawned > 0) sender.flush()
    }

    fun lookFor(part: Part): Part.Look? {
        val base = part.look
        if (base.template == null) return base
        val mine = personal[part]
        if (mine != null && mine.base === base) return mine.look
        if (mine != null && mine.base.template == base.template) {
            val shifted = Personal(base, mine.key, base.copy(content = mine.look.content))
            personal[part] = shifted
            return shifted.look
        }
        needed.add(part)
        return null
    }

    fun personalOf(part: Part): Personal? = personal[part]

    fun personalize(part: Part, mine: Personal) {
        personal[part] = mine
        waiting = true
    }

    fun takeNeeded(into: MutableList<Part>) {
        val iterator = needed.iterator()
        while (iterator.hasNext()) {
            into.add(iterator.next())
            iterator.remove()
        }
    }

    fun personalParts(into: MutableList<Part>) {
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
