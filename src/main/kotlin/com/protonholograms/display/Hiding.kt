package com.protonholograms.display

import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.persistence.PersistentDataType
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor

interface Hiding {

    fun hides(player: Player): Boolean

    fun set(player: Player, off: Boolean)

    companion object {
        fun of(file: File, lane: Executor): Hiding = try {
            Class.forName("org.bukkit.persistence.PersistentDataType")
            PlayerDataHiding()
        } catch (e: ClassNotFoundException) {
            FileHiding(file, lane)
        }
    }
}

class PlayerDataHiding : Hiding {

    private val key = NamespacedKey("protonholograms", "hidden")

    override fun hides(player: Player): Boolean = player.persistentDataContainer.has(key, PersistentDataType.BYTE)

    override fun set(player: Player, off: Boolean) {
        if (off) player.persistentDataContainer.set(key, PersistentDataType.BYTE, 1) else player.persistentDataContainer.remove(key)
    }
}

class FileHiding(private val file: File, private val lane: Executor) : Hiding {

    private val hiding = ConcurrentHashMap.newKeySet<UUID>().apply {
        if (file.isFile) file.readLines().mapNotNullTo(this) { runCatching { UUID.fromString(it.trim()) }.getOrNull() }
    }

    override fun hides(player: Player): Boolean = player.uniqueId in hiding

    override fun set(player: Player, off: Boolean) = set(player.uniqueId, off)

    fun set(id: UUID, off: Boolean) {
        if (if (off) hiding.add(id) else hiding.remove(id)) lane.execute {
            file.parentFile.mkdirs()
            file.writeText(hiding.joinToString("\n"))
        }
    }

    fun hides(id: UUID): Boolean = id in hiding
}
