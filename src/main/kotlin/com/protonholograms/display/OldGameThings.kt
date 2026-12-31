package com.protonholograms.display

import com.github.retrooper.packetevents.PacketEvents
import com.github.retrooper.packetevents.manager.server.ServerVersion
import com.github.retrooper.packetevents.protocol.item.ItemStack
import com.github.retrooper.packetevents.protocol.item.type.ItemTypes
import com.github.retrooper.packetevents.protocol.nbt.NBTCompound
import com.github.retrooper.packetevents.protocol.nbt.NBTIntArray
import com.github.retrooper.packetevents.protocol.nbt.NBTList
import com.github.retrooper.packetevents.protocol.nbt.NBTString
import com.github.retrooper.packetevents.protocol.player.ClientVersion
import com.github.retrooper.packetevents.protocol.world.states.WrappedBlockState
import com.github.retrooper.packetevents.util.MojangAPIUtil
import io.github.retrooper.packetevents.util.SpigotConversionUtil
import org.bukkit.Bukkit
import org.bukkit.Material
import java.util.UUID
import java.util.concurrent.Executors

@Suppress("DEPRECATION")
class OldGameThings(private val version: ServerVersion) : Things {

    private val named = version.isNewerThanOrEquals(ServerVersion.V_1_13)
    private val heads = NamedHeads(version)

    override val noItem: Content = Content.Item(ItemStack.EMPTY)

    override val noBlock: Content = Content.Block(0)

    override fun item(written: String): Content {
        val match = item.matchEntire(written.trim())
            ?: throw IllegalArgumentException(if ('[' in written) GameThings.OLD_DATA else "$written is not an item name")
        val (name, data) = match.destructured
        val stack = stackOf(name.lowercase()) ?: throw IllegalArgumentException("Unknown item 'minecraft:$name'")
        if (data.isNotEmpty()) Bukkit.getUnsafe().modifyItemStack(stack, data)
        return Content.Item(SpigotConversionUtil.fromBukkitItemStack(stack))
    }

    override fun block(written: String): Content {
        val stack = if (named) {
            val data = try {
                Bukkit.createBlockData(written)
            } catch (e: IllegalArgumentException) {
                throw IllegalArgumentException(GameThings.reason(e), e)
            }
            data.material.takeIf { it.isItem }?.let { org.bukkit.inventory.ItemStack(it) }
        } else {
            val name = written.removePrefix("minecraft:").substringBefore('[').lowercase()
            stackOf(name)?.takeIf { it.type.isBlock } ?: throw IllegalArgumentException("Unknown block type 'minecraft:$name'")
        }
        return Content.Block(0, stack?.let(SpigotConversionUtil::fromBukkitItemStack))
    }

    override fun head(owner: String): Content = Content.Item(heads.item(owner))

    private fun stackOf(name: String): org.bukkit.inventory.ItemStack? {
        if (named) return Material.matchMaterial(name)?.takeIf { it.isItem && it != Material.AIR }?.let { org.bukkit.inventory.ItemStack(it) }
        val (id, data) = LegacyItems.of(name) ?: return Material.getMaterial(name.uppercase())?.let { org.bukkit.inventory.ItemStack(it) }
        val material = Material::class.java.getMethod("getMaterial", Int::class.javaPrimitiveType).invoke(null, id) as? Material ?: return null
        return org.bukkit.inventory.ItemStack(material, 1, data.toShort())
    }

    private class Skin(val id: UUID, val name: String?, val texture: String?)

    private class NamedHeads(private val version: ServerVersion) : Heads<Skin>() {

        private val asking = Executors.newSingleThreadExecutor { Thread(it, "ProtonHolograms skins").apply { isDaemon = true } }

        override fun online(name: String): Skin? {
            val player = Bukkit.getPlayerExact(name) ?: return null
            val texture = PacketEvents.getAPI().playerManager.getUser(player)?.profile?.textureProperties?.firstOrNull { it.name == TEXTURES }?.value
            return Skin(player.uniqueId, player.name, texture)
        }

        override fun given(owner: String): Skin = when {
            isTexture(owner) -> Skin(UUID.nameUUIDFromBytes(owner.toByteArray()), null, owner.also(::addressIn))
            isId(owner) -> Skin(UUID.fromString(owner), null, null)
            else -> Skin(UUID.nameUUIDFromBytes("OfflinePlayer:$owner".toByteArray()), owner, null)
        }

        override fun lookUp(owner: String, start: Skin, done: (Skin) -> Unit) = asking.execute {
            try {
                val id = if (isId(owner)) start.id else MojangAPIUtil.requestPlayerUUID(owner)
                val texture = MojangAPIUtil.requestPlayerTextureProperties(id).firstOrNull { it.name == TEXTURES }?.value
                done(Skin(id, start.name, texture))
            } catch (e: Exception) {
                return@execute
            }
        }

        override fun texture(skin: Skin): String? = skin.texture

        override fun skull(skin: Skin): ItemStack {
            val named = version.isNewerThanOrEquals(ServerVersion.V_1_13)
            val item = ItemStack.builder().type(if (named) ItemTypes.PLAYER_HEAD else ItemTypes.SKELETON_SKULL).amount(1).legacyData(if (named) -1 else PLAYER)
            if (skin.texture == null) return item.build()
            val owner = NBTCompound()
            if (version.isNewerThanOrEquals(ServerVersion.V_1_16)) {
                val (most, least) = skin.id.mostSignificantBits to skin.id.leastSignificantBits
                owner.setTag("Id", NBTIntArray(intArrayOf((most shr 32).toInt(), most.toInt(), (least shr 32).toInt(), least.toInt())))
            } else {
                owner.setTag("Id", NBTString(skin.id.toString()))
            }
            val textures = NBTList.createCompoundList().also { it.addTag(NBTCompound().also { one -> one.setTag("Value", NBTString(skin.texture)) }) }
            owner.setTag("Properties", NBTCompound().also { it.setTag(TEXTURES, textures) })
            return item.nbt(NBTCompound().also { it.setTag("SkullOwner", owner) }).build()
        }
    }

    private companion object {
        const val TEXTURES = "textures"
        const val PLAYER = 3
        val item = Regex("(?:minecraft:)?([A-Za-z0-9_]+)\\s*(\\{.*})?")
    }
}

object LegacyItems {

    private val varied = HashMap<String, Pair<Int, Int>>().apply {
        val dyes = listOf("ink_sac", "red_dye", "green_dye", "cocoa_beans", "lapis_lazuli", "purple_dye", "cyan_dye", "light_gray_dye", "gray_dye", "pink_dye", "lime_dye", "yellow_dye", "light_blue_dye", "magenta_dye", "orange_dye", "bone_meal")
        dyes.forEachIndexed { data, name -> put(name, 351 to data) }
        listOf("skeleton_skull", "wither_skeleton_skull", "zombie_head", "player_head", "creeper_head", "dragon_head").forEachIndexed { data, name -> put(name, 397 to data) }
        listOf("cod", "salmon", "tropical_fish", "pufferfish").forEachIndexed { data, name -> put(name, 349 to data) }
        putAll(mapOf("black_dye" to (351 to 0), "brown_dye" to (351 to 3), "blue_dye" to (351 to 4), "white_dye" to (351 to 15)))
        putAll(mapOf("cooked_cod" to (350 to 0), "cooked_salmon" to (350 to 1), "charcoal" to (263 to 1), "enchanted_golden_apple" to (322 to 1)))
    }

    fun of(name: String): Pair<Int, Int>? {
        varied[name]?.let { return it }
        val item = ItemTypes.getByName("minecraft:$name")?.getId(ClientVersion.V_1_12_2) ?: -1
        if (item > 0) return item to 0
        val block = WrappedBlockState.getByString(ClientVersion.V_1_12_2, name).globalId
        return if (block > 0) (block shr 4) to (block and 15) else null
    }
}
