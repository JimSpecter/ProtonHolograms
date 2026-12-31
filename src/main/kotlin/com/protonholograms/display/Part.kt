package com.protonholograms.display

import com.github.retrooper.packetevents.protocol.entity.data.EntityData
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes
import com.github.retrooper.packetevents.protocol.entity.type.EntityType
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes
import com.github.retrooper.packetevents.protocol.player.User
import com.github.retrooper.packetevents.util.Vector3d
import com.github.retrooper.packetevents.util.Vector3f
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity
import io.github.retrooper.packetevents.util.SpigotReflectionUtil
import java.util.Optional
import java.util.UUID

class Part(val kind: Kind, look: Look, place: Place, entityId: Int? = null, val board: Board? = null, val page: Int = 0, spans: List<Span> = emptyList()) {

    enum class Kind { TEXT, ITEM, BLOCK }

    data class Look(val content: Content, val style: Style = Style(), val base: Float = 0f, val template: List<String>? = null) {
        val size = PartSize.of(content, base).scaled(style.size)
    }

    class Span(val line: Int, val from: Float, val to: Float)

    class Place(val world: String, val x: Double, val y: Double, val z: Double, val yaw: Float = 0f)

    val entityId by lazy { entityId ?: SpigotReflectionUtil.generateEntityId() }

    private val uuid = UUID.randomUUID()

    @Volatile
    var look = look

    @Volatile
    var place = place

    @Volatile
    var spans = spans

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
        user.writePacket(WrapperPlayServerSpawnEntity(entityId, Optional.of(uuid), type(), Vector3d(place.x, place.y, place.z), 0f, place.yaw, place.yaw, 0, Optional.empty()))
        user.writePacket(WrapperPlayServerEntityMetadata(entityId, data(indices, look)))
    }

    fun update(user: User, look: Look) {
        val indices = DisplayData.indices ?: return
        user.writePacket(WrapperPlayServerEntityMetadata(entityId, data(indices, look)))
    }

    fun teleport(user: User, place: Place) {
        user.writePacket(WrapperPlayServerEntityTeleport(entityId, Vector3d(place.x, place.y, place.z), place.yaw, 0f, false))
    }

    private fun type(): EntityType = when (kind) {
        Kind.TEXT -> EntityTypes.TEXT_DISPLAY
        Kind.ITEM -> EntityTypes.ITEM_DISPLAY
        Kind.BLOCK -> EntityTypes.BLOCK_DISPLAY
    }

    private fun data(indices: DisplayData.Indices, look: Look): List<EntityData<*>> {
        val style = look.style
        val size = style.size
        val up = look.base * size
        val data = ArrayList<EntityData<*>>()
        data += EntityData(indices.billboard, EntityDataTypes.BYTE, style.facing.id)
        data += EntityData(indices.viewRange, EntityDataTypes.FLOAT, maxOf(1f, (style.distance ?: 0) * CLIENT_RANGE))
        data += EntityData(indices.width, EntityDataTypes.FLOAT, look.size.width)
        data += EntityData(indices.height, EntityDataTypes.FLOAT, look.size.height)
        when (val content = look.content) {
            is Content.Text -> {
                data += EntityData(indices.content, EntityDataTypes.ADV_COMPONENT, content.text)
                data += EntityData(indices.lineWidth, EntityDataTypes.INT, PartSize.NEVER_WRAP)
                data += EntityData(indices.translation, EntityDataTypes.VECTOR3F, Vector3f(0f, up, 0f))
                data += EntityData(indices.scale, EntityDataTypes.VECTOR3F, Vector3f(size, size, size))
                data += EntityData(indices.background, EntityDataTypes.INT, style.background ?: Style.DEFAULT_BACKGROUND)
                data += EntityData(indices.flags, EntityDataTypes.BYTE, style.flags)
            }
            is Content.Item -> {
                val scale = (if (content.skull) 1f else Content.THING) * size
                data += EntityData(indices.content, EntityDataTypes.ITEMSTACK, content.item)
                data += EntityData(indices.itemContext, EntityDataTypes.BYTE, FIXED)
                data += EntityData(indices.translation, EntityDataTypes.VECTOR3F, Vector3f(0f, up + (Content.GAP + Content.THING / 2) * size, 0f))
                data += EntityData(indices.scale, EntityDataTypes.VECTOR3F, Vector3f(scale, scale, scale))
            }
            is Content.Block -> {
                val scale = Content.THING * size
                data += EntityData(indices.content, EntityDataTypes.BLOCK_STATE, content.state)
                data += EntityData(indices.translation, EntityDataTypes.VECTOR3F, Vector3f(-scale / 2, up + Content.GAP * size, -scale / 2))
                data += EntityData(indices.scale, EntityDataTypes.VECTOR3F, Vector3f(scale, scale, scale))
            }
        }
        return data
    }

    private companion object {
        const val FIXED: Byte = 8
        const val CLIENT_RANGE = 1.25f / 64
    }
}
