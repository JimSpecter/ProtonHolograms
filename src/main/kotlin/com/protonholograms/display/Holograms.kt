package com.protonholograms.display

import com.github.retrooper.packetevents.PacketEvents
import com.protonholograms.Console
import com.protonholograms.imports.Imports
import io.fairyproject.bukkit.listener.RegisterAsListener
import io.fairyproject.container.InjectableComponent
import io.fairyproject.container.PostInitialize
import io.fairyproject.container.PreDestroy
import io.fairyproject.mc.scheduler.MCSchedulers
import io.fairyproject.scheduler.response.TaskResponse
import org.bukkit.Bukkit
import org.bukkit.Keyed
import org.bukkit.Location
import org.bukkit.NamespacedKey
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.persistence.PersistentDataType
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
    private val layout = Layout(GameThings())
    private val viewers = ConcurrentHashMap<UUID, Viewer>()
    private val resets = Resets(viewers)
    private val clicks = Clicks()
    private val imports by lazy {
        Imports(Bukkit.getPluginManager().getPlugin("ProtonHolograms")!!.dataFolder.absoluteFile.parentFile) { name ->
            try {
                Sound::class.java.getField(name.uppercase()).get(null).let { it as Keyed }.key.key
            } catch (e: ReflectiveOperationException) {
                null
            }
        }
    }
    private val performer by lazy { Performer(Bukkit.getPluginManager().getPlugin("ProtonHolograms")!!, ::valueOf) }
    private val placeholders by lazy { Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI") }
    private val hiding by lazy { NamespacedKey("protonholograms", "hidden") }
    private val lane = Executors.newSingleThreadExecutor { Thread(it, "ProtonHolograms files").apply { isDaemon = true } }
    private val store by lazy {
        val folder = File(Bukkit.getPluginManager().getPlugin("ProtonHolograms")!!.dataFolder, "holograms")
        HologramStore(HologramFiles(folder, layout), layout, grid, lane, Console::error)
    }

    @PostInitialize
    fun load() {
        store.load()
        PacketEvents.getAPI().eventManager.registerListener(resets)
        PacketEvents.getAPI().eventManager.registerListener(clicks)
        Bukkit.getOnlinePlayers().forEach(::watch)
    }

    fun supported(): Boolean = DisplayData.indices != null

    fun create(name: String, location: Location, text: String, done: (HologramStore.Created) -> Unit) =
        store.create(name, location.world!!.name, location.x, location.y + HEIGHT, location.z, facing(location), text, done)

    fun restyle(name: String, location: Location?, change: (Style) -> Style, done: (HologramStore.Restyled) -> Unit) =
        store.restyle(name, location?.let(::facing), change, done)

    private fun facing(location: Location): Float = (((location.yaw - 180f) % 360f) + 360f) % 360f

    fun delete(name: String, done: (HologramStore.Deleted) -> Unit) = store.delete(name, done)

    fun reline(name: String, page: Int, change: (List<String>) -> List<String>?, done: (HologramStore.Relined) -> Unit) = store.reline(name, page, change, done)

    fun repage(name: String, change: (Pages) -> Pages?, done: (HologramStore.Relined) -> Unit) = store.repage(name, change, done)

    fun pages(name: String): Pages? = store.pages(name)

    fun refusal(line: String): HologramText.Refusal? = layout.refused(listOf(line))?.refusal

    fun move(name: String, location: Location, done: (HologramStore.Moved) -> Unit) =
        store.move(name, location.world!!.name, location.x, location.y + HEIGHT, location.z, done)

    fun reload(done: (HologramStore.Reloaded) -> Unit) = store.reload(done)

    fun names(): List<String> = store.names()

    fun imports(): Map<String, Int> = imports.found()

    fun bring(source: String, done: (Int, List<String>) -> Unit) {
        var notes = emptyList<String>()
        store.bring({ imports.read(source)?.also { notes = it.notes }?.holograms.orEmpty() }) { added, more ->
            (notes + more).forEach { Console.error("ProtonHolograms import from $source. $it") }
            done(added, notes + more)
        }
    }

    fun hide(player: Player, off: Boolean) {
        if (off) player.persistentDataContainer.set(hiding, PersistentDataType.BYTE, 1) else player.persistentDataContainer.remove(hiding)
        viewers[player.uniqueId]?.off = off
    }

    @EventHandler
    fun onJoin(event: PlayerJoinEvent) = watch(event.player)

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        viewers.remove(event.player.uniqueId)?.close(false)
        clicks.forget(event.player.uniqueId)
    }

    @PreDestroy
    fun onDisable() {
        lane.shutdown()
        if (!lane.awaitTermination(10, TimeUnit.SECONDS)) {
            Console.error("ProtonHolograms stopped before its last hologram file jobs finished. Check the holograms folder.")
            lane.shutdownNow()
        }
        PacketEvents.getAPI().eventManager.unregisterListener(resets)
        PacketEvents.getAPI().eventManager.unregisterListener(clicks)
        viewers.values.forEach { it.close(true) }
        viewers.clear()
    }

    private fun watch(player: Player) {
        if (!supported()) return
        val user = PacketEvents.getAPI().playerManager.getUser(player) ?: return
        val sender = UserSender(user)
        val viewer = Viewer(grid, sender, RANGE, BUDGET)
        viewers.put(player.uniqueId, viewer)?.close(false)
        clicks.watch(player.uniqueId, sender.pointer)
        viewer.off = player.persistentDataContainer.has(hiding, PersistentDataType.BYTE)
        var ticks = 0
        var clicked = -CLICK_PAUSE
        var aimed: Aim.Hit? = null
        var aimedAt = 0
        MCSchedulers.getEntityScheduler(player).scheduleAtFixedRate(Callable<TaskResponse<Unit>> {
            if (viewer.closed || !player.isOnline) return@Callable TaskResponse.success(Unit)
            val all = ++ticks % REFRESH == 0
            for (permission in viewer.permissions(all)) viewer.answer(permission, player.hasPermission(permission))
            personalize(player, viewer, all)
            val location = player.location
            val hit = aimOf(player, viewer)
            viewer.aim(hit)
            if (hit != null || ticks - aimedAt > CLICK_LAG) {
                aimed = hit
                aimedAt = ticks
            }
            val side = clicks.take(player.uniqueId)
            val on = aimed
            if (side != null && on != null && ticks - clicked >= CLICK_PAUSE) {
                clicked = ticks
                click(player, viewer, on, side)
            }
            viewer.poll(location.world!!.name, location.x, location.y, location.z)
            TaskResponse.continueTask()
        }, 1L, 1L)
    }

    private fun click(player: Player, viewer: Viewer, hit: Aim.Hit, side: Action.Side) {
        val board = hit.target.board
        val all = board.turning.clicks
        if (all.isEmpty()) {
            viewer.turn(board, if (side == Action.Side.LEFT) -1 else 1)
        } else {
            val actions = all.filter { it.fits(hit.target.page + 1, hit.line, side) && it.needs.all(player::hasPermission) }
            if (actions.isEmpty()) return
            for (action in actions) {
                when {
                    action.kind != Action.Kind.PAGE -> performer.perform(player, action)
                    action.what == Action.NEXT -> viewer.turn(board, 1)
                    action.what == Action.BACK -> viewer.turn(board, -1)
                    else -> viewer.turnTo(board, action.what.toInt() - 1)
                }
            }
            if (actions.any { it.kind == Action.Kind.SOUND }) return
        }
        player.playSound(player.location, CLICK_SOUND, 0.3f, 1.2f)
    }

    private fun aimOf(player: Player, viewer: Viewer): Aim.Hit? {
        val targets = viewer.targets
        if (targets.isEmpty()) return null
        val eye = player.eyeLocation
        return Aim.nearest(Aim.Eye(eye.x, eye.y, eye.z, eye.yaw, eye.pitch), targets, REACH)
    }

    private fun valueOf(player: Player, placeholder: String): String =
        when {
            placeholder == PlaceholderText.PLAYER -> player.name
            placeholders -> PlaceholderBridge.value(player, placeholder)
            else -> placeholder
        }

    private fun personalize(player: Player, viewer: Viewer, all: Boolean) {
        val parts = ArrayList<Part>()
        viewer.takeNeeded(parts)
        if (all) viewer.personalParts(parts)
        for (part in parts.distinct()) {
            val base = part.look
            val template = base.template ?: continue
            val values = PlaceholderText.names(template).map { valueOf(player, it) }
            val key = values.joinToString("\u0000")
            val mine = viewer.personalOf(part)?.takeIf { it.base === base }
            if (mine != null && mine.key == key && base.content is Content.Text) continue
            val look = layout.filled(base, values)
            if (mine == null || mine.look != look) viewer.personalize(part, Viewer.Personal(base, key, look))
        }
    }

    private companion object {
        const val REFRESH = 20
        const val HEIGHT = 2.0
        const val RANGE = 48.0
        const val BUDGET = 32
        const val REACH = 6.0
        const val CLICK_PAUSE = 4
        const val CLICK_LAG = 5
        const val CLICK_SOUND = "minecraft:ui.button.click"
    }
}
