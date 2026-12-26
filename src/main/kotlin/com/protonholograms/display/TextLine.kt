package com.protonholograms.display

import com.github.retrooper.packetevents.protocol.entity.data.EntityData
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes
import com.github.retrooper.packetevents.protocol.player.User
import com.github.retrooper.packetevents.util.Vector3d
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity
import io.github.retrooper.packetevents.util.SpigotReflectionUtil
import net.kyori.adventure.text.Component
import java.util.Optional
import java.util.UUID

class TextLine(
    world: String,
    x: Double,
    y: Double,
    z: Double,
    text: Component,
    entityId: Int? = null,
) {

    val entityId by lazy { entityId ?: SpigotReflectionUtil.generateEntityId() }

    class Look(val text: Component) {
        val size = TextSize.of(text)
    }

    class Place(val world: String, val x: Double, val y: Double, val z: Double)

    private val uuid = UUID.randomUUID()

    @Volatile
    var look = Look(text)

    @Volatile
    var place = Place(world, x, y, z)

    @Volatile
    var removed = false

    fun distanceSquared(px: Double, py: Double, pz: Double): Double {
        val at = place
        val dx = at.x - px
        val dy = at.y - py
        val dz = at.z - pz
        return dx * dx + dy * dy + dz * dz
    }

    fun spawn(user: User, look: Look, place: Place) {
        val indices = DisplayData.indices ?: return
        user.writePacket(WrapperPlayServerSpawnEntity(entityId, Optional.of(uuid), EntityTypes.TEXT_DISPLAY, Vector3d(place.x, place.y, place.z), 0f, 0f, 0f, 0, Optional.empty()))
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

    fun teleport(user: User, place: Place) {
        user.writePacket(WrapperPlayServerEntityTeleport(entityId, Vector3d(place.x, place.y, place.z), 0f, 0f, false))
    }

    private companion object {
        const val CENTER: Byte = 3
    }
}
