package com.protonholograms.display

import com.github.retrooper.packetevents.PacketEvents
import com.github.retrooper.packetevents.manager.server.ServerVersion
import com.github.retrooper.packetevents.protocol.item.ItemStack
import io.github.retrooper.packetevents.util.SpigotConversionUtil
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.inventory.meta.SkullMeta
import org.bukkit.profile.PlayerProfile
import java.net.URI
import java.util.UUID

@Suppress("DEPRECATION")
class GameThings : Things {

    private val heads = ProfileHeads()

    override val noItem: Content by lazy { Content.Item(SpigotConversionUtil.fromBukkitItemStack(org.bukkit.inventory.ItemStack(Material.AIR))) }

    override val noBlock: Content = Content.Block(0)

    override fun item(written: String): Content = try {
        if (!components && written.substringBefore('{').contains('[')) throw IllegalArgumentException(OLD_DATA)
        Content.Item(SpigotConversionUtil.fromBukkitItemStack(Bukkit.getItemFactory().createItemStack(written)))
    } catch (e: IllegalArgumentException) {
        throw IllegalArgumentException(reason(e), e)
    }

    override fun block(written: String): Content = try {
        val data = Bukkit.createBlockData(written)
        val item = data.material.takeIf { it.isItem }?.let { SpigotConversionUtil.fromBukkitItemStack(org.bukkit.inventory.ItemStack(it)) }
        Content.Block(SpigotConversionUtil.fromBukkitBlockData(data).globalId, item)
    } catch (e: IllegalArgumentException) {
        throw IllegalArgumentException(reason(e), e)
    }

    override fun head(owner: String): Content = Content.Item(heads.item(owner))

    private class ProfileHeads : Heads<PlayerProfile>() {

        override fun online(name: String): PlayerProfile? = Bukkit.getPlayerExact(name)?.let(::profileOf)

        override fun given(owner: String): PlayerProfile = when {
            isTexture(owner) -> Bukkit.createPlayerProfile(UUID.nameUUIDFromBytes(owner.toByteArray())).also { it.textures.skin = URI(addressIn(owner)).toURL() }
            isId(owner) -> Bukkit.createPlayerProfile(UUID.fromString(owner))
            else -> Bukkit.createPlayerProfile(owner)
        }

        override fun lookUp(owner: String, start: PlayerProfile, done: (PlayerProfile) -> Unit) {
            start.update().whenComplete { full, _ -> if (full != null) done(full) }
        }

        override fun texture(skin: PlayerProfile): String? = skin.textures.skin?.toString()

        override fun skull(skin: PlayerProfile): ItemStack {
            val item = org.bukkit.inventory.ItemStack(Material.PLAYER_HEAD)
            item.itemMeta = (item.itemMeta as SkullMeta).also { it.ownerProfile = skin }
            return SpigotConversionUtil.fromBukkitItemStack(item)
        }

        private fun profileOf(player: Player): PlayerProfile? = try {
            player.javaClass.getMethod("getPlayerProfile").invoke(player) as? PlayerProfile
        } catch (e: ReflectiveOperationException) {
            null
        }
    }

    companion object {
        const val OLD_DATA = "this server takes the data of an item in { } after its name"
        private val components by lazy { PacketEvents.getAPI().serverManager.version.isNewerThanOrEquals(ServerVersion.V_1_20_5) }
        private val position = Regex(" at position \\d+: .*$")

        fun reason(e: IllegalArgumentException): String =
            (generateSequence<Throwable>(e) { it.cause }.last().message ?: "the game does not know it").replace(position, "").trim().trimEnd('.')
    }
}
