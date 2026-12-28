package com.protonholograms.display

import io.github.retrooper.packetevents.util.SpigotConversionUtil
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.inventory.ItemStack

class GameThings : Things {

    override val noItem: Content by lazy { Content.Item(SpigotConversionUtil.fromBukkitItemStack(ItemStack(Material.AIR))) }

    override val noBlock: Content = Content.Block(0)

    override fun item(written: String): Content = try {
        Content.Item(SpigotConversionUtil.fromBukkitItemStack(Bukkit.getItemFactory().createItemStack(written)))
    } catch (e: IllegalArgumentException) {
        throw IllegalArgumentException(reason(e), e)
    }

    override fun block(written: String): Content = try {
        Content.Block(SpigotConversionUtil.fromBukkitBlockData(Bukkit.createBlockData(written)).globalId)
    } catch (e: IllegalArgumentException) {
        throw IllegalArgumentException(reason(e), e)
    }

    private fun reason(e: IllegalArgumentException): String =
        (generateSequence<Throwable>(e) { it.cause }.last().message ?: "the game does not know it").replace(position, "").trim().trimEnd('.')

    private companion object {
        val position = Regex(" at position \\d+: .*$")
    }
}
