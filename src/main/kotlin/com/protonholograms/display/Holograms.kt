package com.protonholograms.display

import io.fairyproject.bukkit.listener.RegisterAsListener
import io.fairyproject.container.InjectableComponent
import io.fairyproject.container.PreDestroy
import io.fairyproject.mc.scheduler.MCSchedulers
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerRespawnEvent
import java.util.concurrent.CopyOnWriteArrayList

@InjectableComponent
@RegisterAsListener
class Holograms : Listener {

    private val lines = CopyOnWriteArrayList<TextLine>()

    fun supported(): Boolean = DisplayData.indices != null

    fun create(location: Location, text: Component): TextLine {
        val world = location.world!!.name
        val line = TextLine(world, location.x, location.y + HEIGHT, location.z, text)
        lines.add(line)
        Bukkit.getOnlinePlayers().filter { it.world.name == world }.forEach(line::show)
        return line
    }

    @EventHandler
    fun onJoin(event: PlayerJoinEvent) = showLater(event.player)

    @EventHandler
    fun onWorldChange(event: PlayerChangedWorldEvent) = showLater(event.player)

    @EventHandler
    fun onRespawn(event: PlayerRespawnEvent) = showLater(event.player)

    @PreDestroy
    fun onDisable() {
        Bukkit.getOnlinePlayers().forEach { player -> lines.forEach { it.hide(player) } }
        lines.clear()
    }

    private fun showLater(player: Player) {
        MCSchedulers.getEntityScheduler(player).schedule(Runnable {
            if (player.isOnline) lines.filter { it.world == player.world.name }.forEach { it.show(player) }
        }, 1L)
    }

    private companion object {
        const val HEIGHT = 2.0
    }
}
