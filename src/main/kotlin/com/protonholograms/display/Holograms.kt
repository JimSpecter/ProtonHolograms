package com.protonholograms.display

import com.github.retrooper.packetevents.PacketEvents
import io.fairyproject.bukkit.listener.RegisterAsListener
import io.fairyproject.container.InjectableComponent
import io.fairyproject.container.PostInitialize
import io.fairyproject.container.PreDestroy
import io.fairyproject.log.Log
import io.fairyproject.mc.scheduler.MCSchedulers
import io.fairyproject.scheduler.response.TaskResponse
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import java.io.File
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap

@InjectableComponent
@RegisterAsListener
class Holograms : Listener {

    enum class Created { PLACED, NOT_SAVED, NAME_TAKEN, BAD_NAME, RESERVED_NAME, BAD_TEXT }

    enum class Deleted { DELETED, NOT_FOUND, BUSY, NOT_DELETED }

    enum class Edited { EDITED, UNCHANGED, NOT_FOUND, BUSY, NOT_SAVED, BAD_TEXT }

    enum class Moved { MOVED, NOT_FOUND, BUSY, NOT_SAVED }

    private val holograms = ConcurrentHashMap<String, Hologram>()
    private val grid = Grid()
    private val viewers = ConcurrentHashMap<UUID, Viewer>()
    private val resets = Resets(viewers)
    private val files by lazy {
        HologramFiles(File(Bukkit.getPluginManager().getPlugin("ProtonHolograms")!!.dataFolder, "holograms"))
    }

    @PostInitialize
    fun load() {
        files.loadAll().forEach {
            holograms[it.name.lowercase()] = it
            grid.add(it.line)
            it.placed = true
        }
        PacketEvents.getAPI().eventManager.registerListener(resets)
        Bukkit.getOnlinePlayers().forEach(::watch)
    }

    fun supported(): Boolean = DisplayData.indices != null

    fun create(name: String, location: Location, text: String, done: (Created) -> Unit) {
        if (!HologramNames.valid(name)) return done(Created.BAD_NAME)
        if (HologramNames.reserved(name)) return done(Created.RESERVED_NAME)
        if (HologramText.refusal(text) != null) return done(Created.BAD_TEXT)
        val key = name.lowercase()
        val hologram = Hologram(name, location.world!!.name, location.x, location.y + HEIGHT, location.z, text)
        if (holograms.putIfAbsent(key, hologram) != null) return done(Created.NAME_TAKEN)
        MCSchedulers.getAsyncScheduler().schedule(Runnable {
            try {
                files.save(hologram)
            } catch (e: Exception) {
                holograms.remove(key, hologram)
                Log.error("ProtonHolograms could not save the hologram $name because ${e.message}.")
                done(Created.NOT_SAVED)
                return@Runnable
            }
            grid.add(hologram.line)
            hologram.placed = true
            done(Created.PLACED)
        })
    }

    fun delete(name: String, done: (Deleted) -> Unit) {
        val hologram = holograms[name.lowercase()] ?: return done(Deleted.NOT_FOUND)
        if (!hologram.placed || !hologram.busy.compareAndSet(false, true)) return done(Deleted.BUSY)
        MCSchedulers.getAsyncScheduler().schedule(Runnable {
            try {
                files.delete(hologram)
            } catch (e: Exception) {
                hologram.busy.set(false)
                Log.error("ProtonHolograms could not delete the hologram ${hologram.name} because ${e.message}.")
                done(Deleted.NOT_DELETED)
                return@Runnable
            }
            holograms.remove(hologram.name.lowercase(), hologram)
            grid.remove(hologram.line)
            done(Deleted.DELETED)
        })
    }

    fun edit(name: String, text: String, done: (Edited) -> Unit) {
        val hologram = holograms[name.lowercase()] ?: return done(Edited.NOT_FOUND)
        val component = HologramText.parse(text)
        if (HologramText.refusal(component) != null) return done(Edited.BAD_TEXT)
        val look = TextLine.Look(component)
        if (!hologram.placed || !hologram.busy.compareAndSet(false, true)) return done(Edited.BUSY)
        if (hologram.text == text) {
            hologram.busy.set(false)
            return done(Edited.UNCHANGED)
        }
        MCSchedulers.getAsyncScheduler().schedule(Runnable {
            try {
                files.save(hologram, text)
            } catch (e: Exception) {
                hologram.busy.set(false)
                Log.error("ProtonHolograms could not save the new text of the hologram ${hologram.name} because ${e.message}. It keeps its old text.")
                done(Edited.NOT_SAVED)
                return@Runnable
            }
            hologram.text = text
            hologram.line.look = look
            grid.changed(hologram.line)
            hologram.busy.set(false)
            done(Edited.EDITED)
        })
    }

    fun move(name: String, location: Location, done: (Moved) -> Unit) {
        val hologram = holograms[name.lowercase()] ?: return done(Moved.NOT_FOUND)
        val place = TextLine.Place(location.world!!.name, location.x, location.y + HEIGHT, location.z)
        if (!hologram.placed || !hologram.busy.compareAndSet(false, true)) return done(Moved.BUSY)
        MCSchedulers.getAsyncScheduler().schedule(Runnable {
            try {
                files.save(hologram, hologram.text, place)
            } catch (e: Exception) {
                hologram.busy.set(false)
                Log.error("ProtonHolograms could not save the new place of the hologram ${hologram.name} because ${e.message}. It stays where it was.")
                done(Moved.NOT_SAVED)
                return@Runnable
            }
            hologram.place = place
            grid.move(hologram.line, place)
            hologram.busy.set(false)
            done(Moved.MOVED)
        })
    }

    class Reloaded(val added: Int, val removed: Int, val retexted: Int, val moved: Int, val broken: List<String>, val busy: List<String>)

    fun reload(done: (Reloaded) -> Unit) {
        MCSchedulers.getAsyncScheduler().schedule(Runnable {
            val present = files.presentNames()
            val fresh = files.loadAll().associateBy { it.name.lowercase() }
            val diff = HologramDiff.of(HashMap(holograms), fresh, present)
            val busy = ArrayList<String>()
            fun claim(hologram: Hologram): Boolean = hologram.busy.compareAndSet(false, true).also { if (!it) busy += hologram.name }
            var removed = 0
            for (hologram in diff.removed) {
                if (!claim(hologram)) continue
                holograms.remove(hologram.name.lowercase(), hologram)
                grid.remove(hologram.line)
                removed++
            }
            val changed = (diff.retexted.map { it.first } + diff.moved.map { it.first }).distinct()
            var retexted = 0
            var moved = 0
            for (hologram in changed) {
                if (!claim(hologram)) continue
                val file = fresh.getValue(hologram.name.lowercase())
                if (file.text != hologram.text) {
                    hologram.text = file.text
                    hologram.line.look = TextLine.Look(HologramText.parse(file.text))
                    grid.changed(hologram.line)
                    retexted++
                }
                if (diff.moved.any { it.first === hologram }) {
                    hologram.place = file.place
                    grid.move(hologram.line, file.place)
                    moved++
                }
                hologram.busy.set(false)
            }
            var added = 0
            for (hologram in diff.added) {
                if (holograms.putIfAbsent(hologram.name.lowercase(), hologram) != null) continue
                grid.add(hologram.line)
                hologram.placed = true
                added++
            }
            done(Reloaded(added, removed, retexted, moved, diff.broken.map { it.name }, busy))
        })
    }

    fun names(): List<String> = holograms.values.filter { it.placed }.map { it.name }.sortedWith(String.CASE_INSENSITIVE_ORDER)

    @EventHandler
    fun onJoin(event: PlayerJoinEvent) = watch(event.player)

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        viewers.remove(event.player.uniqueId)?.close(false)
    }

    @PreDestroy
    fun onDisable() {
        PacketEvents.getAPI().eventManager.unregisterListener(resets)
        viewers.values.forEach { it.close(true) }
        viewers.clear()
    }

    private fun watch(player: Player) {
        if (!supported()) return
        val user = PacketEvents.getAPI().playerManager.getUser(player) ?: return
        val viewer = Viewer(grid, UserSender(user), RANGE, BUDGET)
        viewers.put(player.uniqueId, viewer)?.close(false)
        MCSchedulers.getEntityScheduler(player).scheduleAtFixedRate(Callable<TaskResponse<Unit>> {
            if (viewer.closed || !player.isOnline) return@Callable TaskResponse.success(Unit)
            val location = player.location
            viewer.poll(location.world!!.name, location.x, location.y, location.z)
            TaskResponse.continueTask()
        }, 1L, 1L)
    }

    private companion object {
        const val HEIGHT = 2.0
        const val RANGE = 48.0
        const val BUDGET = 32
    }
}
