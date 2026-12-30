package com.protonholograms.imports

import org.bukkit.Bukkit
import org.bukkit.Keyed
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.Sound
import org.bukkit.configuration.serialization.ConfigurationSerialization
import org.bukkit.enchantments.Enchantment
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.ItemMeta
import org.bukkit.material.MaterialData

@Suppress("DEPRECATION")
class GameOldThings : OldThings {

    override fun sound(name: String): String? = try {
        (Sound::class.java.getField(name.uppercase()).get(null) as Keyed).key.key
    } catch (e: ReflectiveOperationException) {
        name.takeIf { soundKey.matches(it) }
    }

    override fun item(name: String, data: Int, glint: Boolean, model: Int?): OldThings.Item? {
        val material = material(name, data)?.takeIf { it.isItem && it != Material.AIR } ?: return null
        val item = ItemStack(material)
        if (glint) Enchantment.getByKey(NamespacedKey.minecraft("unbreaking"))?.let { item.addUnsafeEnchantment(it, 1) }
        if (model != null) item.itemMeta = item.itemMeta?.also { it.setCustomModelData(model) }
        return written(item)
    }

    override fun item(saved: Map<*, *>): OldThings.Item? = (thawed(saved) as? ItemStack)?.takeIf { it.type.isItem && it.type != Material.AIR }?.let(::written)

    override fun block(name: String): String? = material(name, 0)?.takeIf { it.isBlock }?.key?.key

    private fun material(name: String, data: Int): Material? = Material.matchMaterial(name) ?: try {
        Material.getMaterial("LEGACY_" + name.uppercase())?.let { Bukkit.getUnsafe().fromLegacy(MaterialData(it, data.toByte())) }
    } catch (e: LinkageError) {
        null
    }

    private fun thawed(saved: Any?): Any? = when (saved) {
        is Map<*, *> -> {
            val inside = saved.entries.associate { it.key.toString() to thawed(it.value) }
            if (ConfigurationSerialization.SERIALIZED_TYPE_KEY in inside) ConfigurationSerialization.deserializeObject(inside) else inside
        }
        is List<*> -> saved.map(::thawed)
        else -> saved
    }

    private fun written(item: ItemStack): OldThings.Item {
        val type = item.type.key.key
        if (!item.hasItemMeta()) return OldThings.Item(type)
        val meta = item.itemMeta ?: return OldThings.Item(type)
        meta.setDisplayName(null)
        meta.lore = null
        val whole = type + dataOf(meta)
        return try {
            Bukkit.getItemFactory().createItemStack(whole)
            OldThings.Item(whole)
        } catch (e: IllegalArgumentException) {
            OldThings.Item(type, whole = false)
        }
    }

    private fun dataOf(meta: ItemMeta): String = try {
        meta.asComponentString
    } catch (e: NoSuchMethodError) {
        meta.asString
    }.let { if (it == "[]" || it == "{}") "" else it }

    private companion object {
        val soundKey = Regex("[a-z0-9_:/-]+\\.[a-z0-9_.:/-]+")
    }
}
