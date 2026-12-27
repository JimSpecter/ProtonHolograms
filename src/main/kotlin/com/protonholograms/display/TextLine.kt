package com.protonholograms.display

import com.github.retrooper.packetevents.protocol.entity.data.EntityData
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes
import com.github.retrooper.packetevents.protocol.player.User
import com.github.retrooper.packetevents.util.Vector3d
import com.github.retrooper.packetevents.util.Vector3f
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
    style: Style = Style(),
    yaw: Float = 0f,
    template: List<String>? = null,
) {

    val entityId by lazy { entityId ?: SpigotReflectionUtil.generateEntityId() }

    class Look(val text: Component, val style: Style = Style(), val template: List<String>? = null) {
        val size = TextSize.of(text).scaled(style.size)

        fun restyled(style: Style) = Look(text, style, template)

        companion object {
            fun of(lines: List<String>, style: Style) = Look(HologramText.parse(lines), style, lines.takeIf { PlaceholderText.names(it).isNotEmpty() })
        }
    }

    class Place(val world: String, val x: Double, val y: Double, val z: Double, val yaw: Float = 0f)

    private val uuid = UUID.randomUUID()

    @Volatile
    var look = Look(text, style, template)

    @Volatile
    var place = Place(world, x, y, z, yaw)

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
        user.writePacket(WrapperPlayServerSpawnEntity(entityId, Optional.of(uuid), EntityTypes.TEXT_DISPLAY, Vector3d(place.x, place.y, place.z), 0f, place.yaw, place.yaw, 0, Optional.empty()))
        user.writePacket(WrapperPlayServerEntityMetadata(entityId, data(indices, look)))
    }

    fun update(user: User, look: Look) {
        val indices = DisplayData.indices ?: return
        user.writePacket(WrapperPlayServerEntityMetadata(entityId, data(indices, look)))
    }

    fun teleport(user: User, place: Place) {
        user.writePacket(WrapperPlayServerEntityTeleport(entityId, Vector3d(place.x, place.y, place.z), place.yaw, 0f, false))
    }

    private fun data(indices: DisplayData.Indices, look: Look): List<EntityData<*>> {
        val style = look.style
        return listOf(
            EntityData(indices.text, EntityDataTypes.ADV_COMPONENT, look.text),
            EntityData(indices.lineWidth, EntityDataTypes.INT, TextSize.NEVER_WRAP),
            EntityData(indices.billboard, EntityDataTypes.BYTE, style.facing.id),
            EntityData(indices.width, EntityDataTypes.FLOAT, look.size.width),
            EntityData(indices.height, EntityDataTypes.FLOAT, look.size.height),
            EntityData(indices.scale, EntityDataTypes.VECTOR3F, Vector3f(style.size, style.size, style.size)),
            EntityData(indices.background, EntityDataTypes.INT, style.background ?: Style.DEFAULT_BACKGROUND),
            EntityData(indices.flags, EntityDataTypes.BYTE, style.flags),
        )
    }
}
