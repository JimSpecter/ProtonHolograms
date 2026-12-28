package com.protonholograms.display

import com.github.retrooper.packetevents.PacketEvents
import com.protonholograms.Console
import io.fairyproject.mc.scheduler.MCSchedulers
import net.kyori.adventure.text.minimessage.MiniMessage
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream

class Performer(private val plugin: Plugin, private val value: (Player, String) -> String) {

    fun perform(player: Player, action: Action) {
        try {
            when (action.kind) {
                Action.Kind.COMMAND -> player.performCommand(filled(player, action.what, ::word))
                Action.Kind.CONSOLE -> {
                    val command = filled(player, action.what, ::word)
                    MCSchedulers.getGlobalScheduler().schedule(Runnable { Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command) })
                }
                Action.Kind.MESSAGE -> {
                    val text = miniMessage.deserialize(filled(player, action.what) { miniMessage.escapeTags(it.replace(colour, "")) })
                    PacketEvents.getAPI().playerManager.getUser(player)?.sendMessage(text)
                }
                Action.Kind.TELEPORT -> teleport(player, Action.Spot.of(action.what))
                Action.Kind.SERVER -> connect(player, action.what)
                Action.Kind.SOUND -> {
                    val words = action.what.split(' ')
                    player.playSound(player.location, words[0], words.getOrNull(1)?.toFloatOrNull() ?: 1f, words.getOrNull(2)?.toFloatOrNull() ?: 1f)
                }
                Action.Kind.PAGE -> Unit
            }
        } catch (e: Exception) {
            Console.error("ProtonHolograms could not do \"${action.key} ${action.what}\" for ${player.name} because $e.")
        }
    }

    private fun filled(player: Player, written: String, safe: (String) -> String): String =
        PlaceholderText.each(written) { safe(value(player, it)) }.replace(PLAYER, safe(player.name))

    private fun word(value: String): String = value.replace(colour, "").filter { it.isLetterOrDigit() || it in "_-." }

    private fun teleport(player: Player, spot: Action.Spot) {
        val world = Bukkit.getWorld(spot.world)
        if (world == null) {
            Console.error("ProtonHolograms could not teleport ${player.name}, because there is no world named ${spot.world}.")
            return
        }
        val now = player.location
        val to = Location(world, spot.x, spot.y, spot.z, spot.yaw ?: now.yaw, spot.pitch ?: now.pitch)
        try {
            player.teleportAsync(to)
        } catch (e: NoSuchMethodError) {
            player.teleport(to)
        }
    }

    private fun connect(player: Player, server: String) {
        val messenger = Bukkit.getMessenger()
        if (!messenger.isOutgoingChannelRegistered(plugin, PROXY)) messenger.registerOutgoingPluginChannel(plugin, PROXY)
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use {
            it.writeUTF("Connect")
            it.writeUTF(server)
        }
        player.sendPluginMessage(plugin, PROXY, bytes.toByteArray())
    }

    private companion object {
        const val PLAYER = "{player}"
        const val PROXY = "BungeeCord"
        val colour = Regex("§.")
        val miniMessage = MiniMessage.miniMessage()
    }
}
