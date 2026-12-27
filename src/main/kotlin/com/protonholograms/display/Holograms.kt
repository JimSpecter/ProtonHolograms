package com.protonholograms.display

import com.protonholograms.Console
import com.github.retrooper.packetevents.PacketEvents
import io.fairyproject.bukkit.listener.RegisterAsListener
import io.fairyproject.container.InjectableComponent
import io.fairyproject.container.PostInitialize
import io.fairyproject.container.PreDestroy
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
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@InjectableComponent
@RegisterAsListener
class Holograms : Listener {

    private val grid = Grid()
    private val viewers = ConcurrentHashMap<UUID, Viewer>()
    private val resets = Resets(viewers)
    private val placeholders by lazy { Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI") }
    private val lane = Executors.newSingleThreadExecutor { Thread(it, "ProtonHolograms files").apply { isDaemon = true } }
    private val store by lazy {
        val folder = File(Bukkit.getPluginManager().getPlugin("ProtonHolograms")!!.dataFolder, "holograms")
        HologramStore(HologramFiles(folder), grid, lane, Console::error)
    }

    @PostInitialize
    fun load() {
        store.load()
        PacketEvents.getAPI().eventManager.registerListener(resets)
        Bukkit.getOnlinePlayers().forEach(::watch)
    }

    fun supported(): Boolean = DisplayData.indices != null

    fun create(name: String, location: Location, text: String, done: (HologramStore.Created) -> Unit) =
        store.create(name, location.world!!.name, location.x, location.y + HEIGHT, location.z, facing(location), text, done)

    fun restyle(name: String, location: Location?, change: (Style) -> Style, done: (HologramStore.Restyled) -> Unit) =
        store.restyle(name, location?.let(::facing), change, done)

    private fun facing(location: Location): Float = (((location.yaw - 180f) % 360f) + 360f) % 360f

    fun delete(name: String, done: (HologramStore.Deleted) -> Unit) = store.delete(name, done)

    fun reline(name: String, change: (List<String>) -> List<String>?, done: (HologramStore.Relined) -> Unit) = store.reline(name, change, done)

    fun lines(name: String): List<String>? = store.lines(name)

    fun move(name: String, location: Location, done: (HologramStore.Moved) -> Unit) =
        store.move(name, location.world!!.name, location.x, location.y + HEIGHT, location.z, done)

    fun reload(done: (HologramStore.Reloaded) -> Unit) = store.reload(done)

    fun names(): List<String> = store.names()

    @EventHandler
    fun onJoin(event: PlayerJoinEvent) = watch(event.player)

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        viewers.remove(event.player.uniqueId)?.close(false)
    }

    @PreDestroy
    fun onDisable() {
        lane.shutdown()
        if (!lane.awaitTermination(10, TimeUnit.SECONDS)) {
            Console.error("ProtonHolograms stopped before its last hologram file jobs finished. Check the holograms folder.")
            lane.shutdownNow()
        }
        PacketEvents.getAPI().eventManager.unregisterListener(resets)
        viewers.values.forEach { it.close(true) }
        viewers.clear()
    }

    private fun watch(player: Player) {
        if (!supported()) return
        val user = PacketEvents.getAPI().playerManager.getUser(player) ?: return
        val viewer = Viewer(grid, UserSender(user), RANGE, BUDGET, placeholders)
        viewers.put(player.uniqueId, viewer)?.close(false)
        var ticks = 0
        MCSchedulers.getEntityScheduler(player).scheduleAtFixedRate(Callable<TaskResponse<Unit>> {
            if (viewer.closed || !player.isOnline) return@Callable TaskResponse.success(Unit)
            if (viewer.personalizing) personalize(player, viewer, ++ticks % REFRESH == 0)
            val location = player.location
            viewer.poll(location.world!!.name, location.x, location.y, location.z)
            TaskResponse.continueTask()
        }, 1L, 1L)
    }

    private fun personalize(player: Player, viewer: Viewer, all: Boolean) {
        val lines = ArrayList<TextLine>()
        viewer.takeNeeded(lines)
        if (all) viewer.personalLines(lines)
        for (line in lines.distinct()) {
            val base = line.look
            val template = base.template ?: continue
            val values = PlaceholderText.names(template).map { PlaceholderBridge.value(player, it) }
            val key = values.joinToString("\u0000")
            val mine = viewer.personalOf(line)
            if (mine != null && mine.base === base && mine.key == key) continue
            viewer.personalize(line, Viewer.Personal(base, key, TextLine.Look(PlaceholderText.fill(template, values), base.style, template)))
        }
    }

    private companion object {
        const val REFRESH = 20
        const val HEIGHT = 2.0
        const val RANGE = 48.0
        const val BUDGET = 32
    }
}
