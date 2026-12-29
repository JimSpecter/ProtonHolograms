package com.protonholograms.display

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

class Viewer(
    private val grid: Grid,
    private val sender: Sender,
    private val range: Double,
    private val budget: Int,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    class Personal(val base: Part.Look, val key: String, val look: Part.Look)

    interface Sender {
        fun ready(): Boolean
        fun spawn(part: Part, look: Part.Look, place: Part.Place)
        fun update(part: Part, look: Part.Look)
        fun teleport(part: Part, place: Part.Place)
        fun destroy(ids: IntArray)
        fun point(x: Double, y: Double, z: Double, first: Boolean)
        fun unpoint()
        fun flush()
        fun later(task: Runnable)
    }

    private class Sent(val look: Part.Look, val place: Part.Place)

    private val shown = HashMap<Part, Sent>()
    private val personal = ConcurrentHashMap<Part, Personal>()
    private val needed = ConcurrentHashMap.newKeySet<Part>()
    private val turned = ConcurrentHashMap<Board, Int>()
    private val showing = HashMap<Board, Int>()
    private val answers = ConcurrentHashMap<String, Boolean>()
    private val asked = ConcurrentHashMap.newKeySet<String>()
    private val leaving = ArrayList<Part>()
    private val stale = ArrayList<Part>()
    private val near = ArrayList<Part>()
    private val busy = AtomicBoolean()
    private val resets = AtomicInteger()
    private var shownWorld: String? = null
    private var configuring = false
    private var now = 0L

    @Volatile
    private var waiting = false

    @Volatile
    private var nextTurn = Long.MAX_VALUE

    @Volatile
    var targets: List<Aim.Target> = emptyList()
        private set

    @Volatile
    private var aimed: Aim.Hit? = null

    private var pointing = false

    @Volatile
    var off = false
        set(value) {
            field = value
            waiting = true
        }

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
        if (!moved && version == polledVersion && stamp == polledResets && !waiting && clock() < nextTurn) return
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
        now = clock()
        if (world != shownWorld) {
            leaving.addAll(shown.keys)
            shown.clear()
            forgetPages()
            shownWorld = world
        }
        grid.near(world, x, y, z, maxOf(range, grid.farthest.toDouble()), near)
        near.removeAll { outside(it, x, y, z, 0.0) }
        choosePages()
        personal.keys.removeIf { it.removed || it.place.world != world || outside(it, x, y, z, MARGIN) || turnedAway(it) && it.page != wanted(it.board!!) }
        val iterator = shown.entries.iterator()
        while (iterator.hasNext()) {
            val (part, sent) = iterator.next()
            val far = part.place.world != world || outside(part, x, y, z, MARGIN)
            if (far && part.board != null) {
                showing.remove(part.board)
                turned.remove(part.board)
            }
            if (far || part.removed || hidden(part)) {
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
        near.removeAll { it in shown || hidden(it) || lookFor(it) == null }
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
        targets = clickable()
        if (destroyed || updated > 0 || spawned > 0) sender.flush()
    }

    private fun clickable(): List<Aim.Target> {
        val boards = shown.entries.filter { it.key.board?.turning?.clickable == true }
        if (boards.isEmpty()) return emptyList()
        return boards.groupBy { it.key.board!! }.map { (board, parts) ->
            val style = parts[0].value.look.style
            val halfWidth = parts.maxOf { PartSize.halfWidth(it.value.look.content) } * style.size
            val top = parts.maxOf { it.value.look.base + it.value.look.content.height } * style.size
            val spans = parts.flatMap { it.key.spans }.map { Part.Span(it.line, it.from * style.size, it.to * style.size) }
            Aim.Target(board, parts[0].value.place, style.facing, halfWidth.toDouble(), top.toDouble(), parts[0].key.page, spans)
        }
    }

    fun aim(hit: Aim.Hit?) {
        val last = aimed
        if (hit == null && last == null) return
        if (hit != null && last != null && abs(hit.x - last.x) < NUDGE && abs(hit.y - last.y) < NUDGE && abs(hit.z - last.z) < NUDGE) return
        aimed = hit
        try {
            sender.later(::point)
        } catch (e: RuntimeException) {
            aimed = null
        }
    }

    @Synchronized
    private fun point() {
        if (closed || configuring || !sender.ready()) return
        val hit = aimed
        if (hit == null) {
            if (!pointing) return
            sender.unpoint()
        } else {
            sender.point(hit.x, hit.y, hit.z, !pointing)
        }
        pointing = hit != null
        sender.flush()
    }

    fun turn(board: Board, by: Int) = turnTo(board, wanted(board) + by)

    fun turnTo(board: Board, page: Int) {
        turned[board] = Math.floorMod(page, board.turning.pages)
        waiting = true
    }

    private fun wanted(board: Board): Int {
        val turning = board.turning
        return if (turning.alone) turning.pageAt(now) else (turned[board] ?: 0).coerceAtMost(turning.pages - 1)
    }

    private fun turnedAway(part: Part): Boolean = part.board != null && (showing[part.board] ?: 0) != part.page

    private fun hidden(part: Part): Boolean = off || turnedAway(part) || !allowed(part)

    private fun allowed(part: Part): Boolean {
        val permission = part.look.style.permission ?: return true
        val answer = answers[permission]
        if (answer == null) asked.add(permission)
        return answer == true
    }

    private fun outside(part: Part, x: Double, y: Double, z: Double, margin: Double): Boolean {
        val reach = (part.look.style.distance?.toDouble() ?: range) + margin
        return part.distanceSquared(x, y, z) > reach * reach
    }

    fun permissions(all: Boolean): List<String> = asked.filter { all || !answers.containsKey(it) }

    fun answer(permission: String, yes: Boolean) {
        if (answers.put(permission, yes) != yes) waiting = true
    }

    private fun choosePages() {
        val unready = HashSet<Board>()
        val boards = HashSet<Board>()
        for (part in near) {
            val board = part.board ?: continue
            boards += board
            if (part.page == wanted(board) && lookFor(part) == null) unready += board
        }
        for (board in boards) if (board !in showing || board !in unready) showing[board] = wanted(board)
        nextTurn = boards.minOfOrNull { it.turning.after(now) } ?: Long.MAX_VALUE
    }

    private fun forgetPages() {
        showing.clear()
        turned.clear()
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
        forgetPages()
        shownWorld = null
        targets = emptyList()
        aimed = null
        pointing = false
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
            }
            if (pointing) sender.unpoint()
            sender.flush()
        }
        shown.clear()
        leaving.clear()
    }

    private companion object {
        const val MARGIN = 8.0
        const val MOVE = 4.0
        const val NUDGE = 0.1
    }
}
