package com.protonholograms.display

import com.github.retrooper.packetevents.protocol.item.ItemStack
import io.github.retrooper.packetevents.util.SpigotConversionUtil
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.inventory.meta.SkullMeta
import org.bukkit.profile.PlayerProfile
import java.net.URI
import java.util.Base64
import java.util.UUID
import java.util.concurrent.TimeUnit

@Suppress("DEPRECATION")
class GameThings : Things {

    private class Head(@Volatile var item: ItemStack, @Volatile var skin: String?, val asked: Long)

    private val heads = object : LinkedHashMap<String, Head>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, Head>) = size > MOST_HEADS
    }

    override val noItem: Content by lazy { Content.Item(SpigotConversionUtil.fromBukkitItemStack(org.bukkit.inventory.ItemStack(Material.AIR))) }

    override val noBlock: Content = Content.Block(0)

    override fun item(written: String): Content = try {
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

    override fun head(owner: String): Content = Content.Item(headItem(owner))

    private fun headItem(owner: String): ItemStack {
        if (!name.matches(owner) && !uuid.matches(owner) && !owner.startsWith(TEXTURE)) {
            throw IllegalArgumentException("a head is a player name, a player id or a skin texture")
        }
        val online = if (name.matches(owner)) Bukkit.getPlayerExact(owner)?.let(::profileOf) else null
        val skin = online?.textures?.skin?.toString()
        val now = System.nanoTime()
        synchronized(heads) {
            val known = heads[owner]
            if (known != null && (skin == null || skin == known.skin)) {
                if (skin != null || now - known.asked < TimeUnit.MINUTES.toNanos(if (known.skin == null) RETRY else REFRESH)) return known.item
            }
            if (online != null && skin != null) return Head(skull(online), skin, now).also { heads[owner] = it }.item
            val profile = profile(owner)
            val head = Head(known?.item ?: skull(profile), known?.skin ?: profile.textures.skin?.toString(), now)
            heads[owner] = head
            if (!owner.startsWith(TEXTURE)) {
                profile.update().whenComplete { full, _ ->
                    val found = full?.textures?.skin
                    if (found != null) {
                        head.item = skull(full)
                        head.skin = found.toString()
                    }
                }
            }
            return head.item
        }
    }

    private fun profile(owner: String): PlayerProfile = when {
        owner.startsWith(TEXTURE) -> Bukkit.createPlayerProfile(UUID.nameUUIDFromBytes(owner.toByteArray())).also { it.textures.skin = skinIn(owner) }
        uuid.matches(owner) -> Bukkit.createPlayerProfile(UUID.fromString(owner))
        else -> Bukkit.createPlayerProfile(owner)
    }

    private fun skinIn(texture: String) = try {
        val json = String(Base64.getDecoder().decode(texture), Charsets.UTF_8)
        URI(url.find(json)!!.groupValues[1]).toURL()
    } catch (e: RuntimeException) {
        throw IllegalArgumentException("the skin texture is not whole", e)
    }

    private fun profileOf(player: org.bukkit.entity.Player): PlayerProfile? = try {
        player.javaClass.getMethod("getPlayerProfile").invoke(player) as? PlayerProfile
    } catch (e: ReflectiveOperationException) {
        null
    }

    private fun skull(profile: PlayerProfile): ItemStack {
        val item = org.bukkit.inventory.ItemStack(Material.PLAYER_HEAD)
        item.itemMeta = (item.itemMeta as SkullMeta).also { it.ownerProfile = profile }
        return SpigotConversionUtil.fromBukkitItemStack(item)
    }

    private fun reason(e: IllegalArgumentException): String =
        (generateSequence<Throwable>(e) { it.cause }.last().message ?: "the game does not know it").replace(position, "").trim().trimEnd('.')

    private companion object {
        const val MOST_HEADS = 1000
        const val RETRY = 10L
        const val REFRESH = 720L
        const val TEXTURE = "eyJ"
        val position = Regex(" at position \\d+: .*$")
        val name = Regex("[.A-Za-z0-9_]{1,17}")
        val uuid = Regex("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")
        val url = Regex("\"url\"\\s*:\\s*\"(https?://textures\\.minecraft\\.net/[^\"]+)\"")
    }
}
