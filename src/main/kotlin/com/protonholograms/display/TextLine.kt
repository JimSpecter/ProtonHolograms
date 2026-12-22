package com.protonholograms.display

import com.github.retrooper.packetevents.PacketEvents
import com.github.retrooper.packetevents.protocol.entity.data.EntityData
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes
import com.github.retrooper.packetevents.util.Vector3d
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity
import io.github.retrooper.packetevents.util.SpigotReflectionUtil
import net.kyori.adventure.text.Component
import org.bukkit.entity.Player
import java.util.Optional
import java.util.UUID

class TextLine(val world: String, private val x: Double, private val y: Double, private val z: Double, private val text: Component) {

    private val entityId = SpigotReflectionUtil.generateEntityId()
    private val uuid = UUID.randomUUID()

    fun show(player: Player) {
        val (textIndex, billboardIndex) = DisplayData.indices ?: return
        val players = PacketEvents.getAPI().playerManager
        players.sendPacket(player, WrapperPlayServerSpawnEntity(entityId, Optional.of(uuid), EntityTypes.TEXT_DISPLAY, Vector3d(x, y, z), 0f, 0f, 0f, 0, Optional.empty()))
        players.sendPacket(player, WrapperPlayServerEntityMetadata(entityId, listOf(
            EntityData(textIndex, EntityDataTypes.ADV_COMPONENT, text),
            EntityData(billboardIndex, EntityDataTypes.BYTE, CENTER),
        )))
    }

    fun hide(player: Player) {
        PacketEvents.getAPI().playerManager.sendPacket(player, WrapperPlayServerDestroyEntities(entityId))
    }

    private companion object {
        const val CENTER: Byte = 3
    }
}
