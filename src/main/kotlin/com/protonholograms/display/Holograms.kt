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

    enum class Created { PLACED, NOT_SAVED, NAME_TAKEN, BAD_NAME, RESERVED_NAME }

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
        }
        PacketEvents.getAPI().eventManager.registerListener(resets)
        Bukkit.getOnlinePlayers().forEach(::watch)
    }

    fun supported(): Boolean = DisplayData.indices != null

    fun create(name: String, location: Location, text: String, done: (Created) -> Unit) {
        if (!HologramNames.valid(name)) return done(Created.BAD_NAME)
        if (HologramNames.reserved(name)) return done(Created.RESERVED_NAME)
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
            done(Created.PLACED)
        })
    }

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
