package com.protonholograms.display

import com.github.retrooper.packetevents.manager.server.ServerVersion
import com.github.retrooper.packetevents.protocol.entity.data.EntityData
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes
import com.github.retrooper.packetevents.protocol.entity.type.EntityType
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes
import com.github.retrooper.packetevents.protocol.item.ItemStack
import com.github.retrooper.packetevents.protocol.player.ClientVersion
import com.github.retrooper.packetevents.protocol.player.Equipment
import com.github.retrooper.packetevents.protocol.player.EquipmentSlot
import com.github.retrooper.packetevents.protocol.player.User
import com.github.retrooper.packetevents.util.Vector3d
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityEquipment
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetPassengers
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity
import io.github.retrooper.packetevents.util.SpigotReflectionUtil
import net.kyori.adventure.text.Component
import java.util.Optional
import java.util.UUID
import java.util.WeakHashMap

class StandSender(user: User) : UserSender(user) {

    private class Stand(val row: Stands.Row, val id: Int, val rider: Int?)

    private class Shown(val stands: List<Stand>, val place: Part.Place)

    private val shown = WeakHashMap<Part, Shown>()

    override fun spawn(part: Part, look: Part.Look, place: Part.Place) {
        val stands = Stands.of(look).map { row -> Stand(row, newId(), if (row is Stands.Row.Item) newId() else null) }
        for (stand in stands) spawn(stand, place)
        shown[part] = Shown(stands, place)
    }

    override fun update(part: Part, look: Part.Look) {
        val now = shown[part] ?: return
        val rows = Stands.of(look)
        if (rows.map { it.up to it.javaClass } != now.stands.map { it.row.up to it.row.javaClass }) {
            destroy(listOf(part))
            spawn(part, look, now.place)
            return
        }
        shown[part] = Shown(
            now.stands.zip(rows) { stand, row ->
                if (row != stand.row) dress(stand.id, stand.rider, row)
                Stand(row, stand.id, stand.rider)
            },
            now.place,
        )
    }

    override fun teleport(part: Part, place: Part.Place) {
        val now = shown[part] ?: return
        for (stand in now.stands) user.writePacket(WrapperPlayServerEntityTeleport(stand.id, at(stand.row, place), place.yaw, 0f, false))
        shown[part] = Shown(now.stands, place)
    }

    override fun destroy(parts: List<Part>) {
        val ids = parts.flatMap { part -> shown.remove(part)?.stands.orEmpty().flatMap { listOfNotNull(it.id, it.rider) } }
        if (ids.isNotEmpty()) remove(*ids.toIntArray())
    }

    override fun point(x: Double, y: Double, z: Double, first: Boolean) {
        val at = Vector3d(x, y - SLIME / 2, z)
        if (first) {
            appear(pointer, EntityTypes.SLIME, at, 0f)
            user.writePacket(WrapperPlayServerEntityMetadata(pointer, listOf(EntityData(FLAGS, EntityDataTypes.BYTE, INVISIBLE))))
        } else {
            user.writePacket(WrapperPlayServerEntityTeleport(pointer, at, 0f, 0f, false))
        }
    }

    private fun spawn(stand: Stand, place: Part.Place) {
        val at = at(stand.row, place)
        appear(stand.id, EntityTypes.ARMOR_STAND, at, place.yaw)
        val row = stand.row
        val data = arrayListOf<EntityData<*>>(
            EntityData(FLAGS, EntityDataTypes.BYTE, INVISIBLE),
            EntityData(STAND, EntityDataTypes.BYTE, if (row is Stands.Row.Block) SMALL_MARKER else MARKER),
        )
        if (row is Stands.Row.Text) data += name(row.text)
        user.writePacket(WrapperPlayServerEntityMetadata(stand.id, data))
        if (stand.rider != null) appear(stand.rider, EntityTypes.ITEM, at, 0f)
        if (row !is Stands.Row.Text) dress(stand.id, stand.rider, row)
        if (stand.rider != null) user.writePacket(WrapperPlayServerSetPassengers(stand.id, intArrayOf(stand.rider)))
    }

    private fun dress(id: Int, rider: Int?, row: Stands.Row) {
        when (row) {
            is Stands.Row.Text -> user.writePacket(WrapperPlayServerEntityMetadata(id, name(row.text)))
            is Stands.Row.Item -> user.writePacket(WrapperPlayServerEntityMetadata(rider!!, listOf(EntityData(ITEM, EntityDataTypes.ITEMSTACK, row.item))))
            is Stands.Row.Block -> user.writePacket(WrapperPlayServerEntityEquipment(id, listOf(Equipment(EquipmentSlot.HELMET, row.item))))
        }
    }

    private fun name(text: Component): List<EntityData<*>> = listOf(
        EntityData(NAME, EntityDataTypes.OPTIONAL_ADV_COMPONENT, Optional.of(text)),
        EntityData(NAME_SHOWN, EntityDataTypes.BOOLEAN, true),
    )

    private fun appear(id: Int, type: EntityType, at: Vector3d, yaw: Float) =
        user.writePacket(WrapperPlayServerSpawnEntity(id, Optional.of(UUID.randomUUID()), type, at, 0f, yaw, yaw, 0, Optional.of(Vector3d.zero())))

    private fun at(row: Stands.Row, place: Part.Place) = Vector3d(place.x, place.y + row.up, place.z)

    private fun newId() = SpigotReflectionUtil.generateEntityId()

    companion object {
        private const val INVISIBLE: Byte = 0x20
        private const val MARKER: Byte = 0x10
        private const val SMALL_MARKER: Byte = 0x11
        private const val SLIME = 0.52
        private const val FLAGS = 0
        private const val NAME = 2
        private const val NAME_SHOWN = 3
        private const val ITEM = 8
        private const val STAND = 15

        fun needed(server: ServerVersion, client: ClientVersion): Boolean =
            server.isOlderThan(ServerVersion.V_1_19_4) || client.isOlderThan(ClientVersion.V_1_19_4)
    }
}

object Stands {

    sealed interface Row {

        val up: Double

        data class Text(override val up: Double, val text: Component) : Row

        data class Item(override val up: Double, val item: ItemStack) : Row

        data class Block(override val up: Double, val item: ItemStack) : Row
    }

    fun of(look: Part.Look): List<Row> {
        val middle = look.base + Content.GAP + Content.THING / 2.0
        return when (val content = look.content) {
            is Content.Text -> {
                val rows = HologramText.rows(content.text)
                rows.mapIndexedNotNull { at, row ->
                    if (HologramText.blank(row)) null else Row.Text(look.base + (rows.size - at) * Content.ROW.toDouble() - NAME_TOP, row)
                }
            }
            is Content.Item -> if (content.item.isEmpty) emptyList() else listOf(Row.Item(middle - ITEM_MIDDLE, content.item))
            is Content.Block -> content.item?.let { listOf(Row.Block(middle - HEAD_MIDDLE, it)) }.orEmpty()
            else -> emptyList()
        }
    }

    private const val NAME_TOP = 0.5
    private const val ITEM_MIDDLE = 0.35
    private const val HEAD_MIDDLE = 0.95
}
