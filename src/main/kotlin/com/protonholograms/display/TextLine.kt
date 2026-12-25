package com.protonholograms.display

import com.github.retrooper.packetevents.protocol.entity.data.EntityData
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes
import com.github.retrooper.packetevents.protocol.player.User
import com.github.retrooper.packetevents.util.Vector3d
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity
import io.github.retrooper.packetevents.util.SpigotReflectionUtil
import net.kyori.adventure.text.Component
import java.util.Optional
import java.util.UUID

class TextLine(
    val world: String,
    val x: Double,
    val y: Double,
    val z: Double,
    text: Component,
    val entityId: Int = SpigotReflectionUtil.generateEntityId(),
) {

    class Look(val text: Component) {
        val size = TextSize.of(text)
    }

    private val uuid = UUID.randomUUID()

    @Volatile
    var look = Look(text)

    @Volatile
    var removed = false

    fun distanceSquared(px: Double, py: Double, pz: Double): Double {
        val dx = x - px
        val dy = y - py
        val dz = z - pz
        return dx * dx + dy * dy + dz * dz
    }

    fun spawn(user: User, look: Look) {
        val indices = DisplayData.indices ?: return
        user.writePacket(WrapperPlayServerSpawnEntity(entityId, Optional.of(uuid), EntityTypes.TEXT_DISPLAY, Vector3d(x, y, z), 0f, 0f, 0f, 0, Optional.empty()))
        user.writePacket(WrapperPlayServerEntityMetadata(entityId, listOf(
            EntityData(indices.text, EntityDataTypes.ADV_COMPONENT, look.text),
            EntityData(indices.billboard, EntityDataTypes.BYTE, CENTER),
            EntityData(indices.width, EntityDataTypes.FLOAT, look.size.width),
            EntityData(indices.height, EntityDataTypes.FLOAT, look.size.height),
        )))
    }

    fun update(user: User, look: Look) {
        val indices = DisplayData.indices ?: return
        user.writePacket(WrapperPlayServerEntityMetadata(entityId, listOf(
            EntityData(indices.text, EntityDataTypes.ADV_COMPONENT, look.text),
            EntityData(indices.width, EntityDataTypes.FLOAT, look.size.width),
            EntityData(indices.height, EntityDataTypes.FLOAT, look.size.height),
        )))
    }

    private companion object {
        const val CENTER: Byte = 3
    }
}
