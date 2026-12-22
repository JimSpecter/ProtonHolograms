package com.protonholograms.display

import io.fairyproject.bukkit.listener.RegisterAsListener
import io.fairyproject.container.InjectableComponent
import io.fairyproject.container.PostInitialize
import io.fairyproject.container.PreDestroy
import io.fairyproject.log.Log
import io.fairyproject.mc.scheduler.MCSchedulers
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerRespawnEvent
import java.io.File
import java.util.concurrent.ConcurrentHashMap

@InjectableComponent
@RegisterAsListener
class Holograms : Listener {

    enum class Created { PLACED, NOT_SAVED, NAME_TAKEN, BAD_NAME }

    private val holograms = ConcurrentHashMap<String, Hologram>()
    private val files by lazy {
        HologramFiles(File(Bukkit.getPluginManager().getPlugin("ProtonHolograms")!!.dataFolder, "holograms"))
    }

    @PostInitialize
    fun load() {
        files.loadAll().forEach { holograms[it.name.lowercase()] = it }
        Bukkit.getOnlinePlayers().forEach(::showLater)
    }

    fun supported(): Boolean = DisplayData.indices != null

    fun create(name: String, location: Location, text: String, done: (Created) -> Unit) {
        if (!NAME.matches(name)) return done(Created.BAD_NAME)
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
            Bukkit.getOnlinePlayers().filter { it.world.name == hologram.world }.forEach(hologram.line::show)
            done(Created.PLACED)
        })
    }

    @EventHandler
    fun onJoin(event: PlayerJoinEvent) = showLater(event.player)

    @EventHandler
    fun onWorldChange(event: PlayerChangedWorldEvent) = showLater(event.player)

    @EventHandler
    fun onRespawn(event: PlayerRespawnEvent) = showLater(event.player)

    @PreDestroy
    fun onDisable() {
        Bukkit.getOnlinePlayers().forEach { player -> holograms.values.forEach { it.line.hide(player) } }
    }

    private fun showLater(player: Player) {
        MCSchedulers.getEntityScheduler(player).schedule(Runnable {
            if (player.isOnline) holograms.values.filter { it.world == player.world.name }.forEach { it.line.show(player) }
        }, 1L)
    }

    private companion object {
        const val HEIGHT = 2.0
        val NAME = Regex("[A-Za-z0-9_-]{1,32}")
    }
}
