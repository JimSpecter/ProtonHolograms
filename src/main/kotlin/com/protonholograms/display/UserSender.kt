package com.protonholograms.display

import com.github.retrooper.packetevents.netty.channel.ChannelHelper
import com.github.retrooper.packetevents.protocol.ConnectionState
import com.github.retrooper.packetevents.protocol.entity.data.EntityData
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes
import com.github.retrooper.packetevents.protocol.player.User
import com.github.retrooper.packetevents.util.Vector3d
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity
import io.github.retrooper.packetevents.util.SpigotReflectionUtil
import java.util.Optional
import java.util.UUID

class UserSender(private val user: User) : Viewer.Sender {

    val pointer = SpigotReflectionUtil.generateEntityId()

    override fun ready(): Boolean = user.encoderState == ConnectionState.PLAY && ChannelHelper.isOpen(user.channel)

    override fun spawn(part: Part, look: Part.Look, place: Part.Place) = part.spawn(user, look, place)

    override fun update(part: Part, look: Part.Look) = part.update(user, look)

    override fun teleport(part: Part, place: Part.Place) = part.teleport(user, place)

    override fun destroy(ids: IntArray) = user.writePacket(WrapperPlayServerDestroyEntities(*ids))

    override fun point(x: Double, y: Double, z: Double, first: Boolean) {
        val at = Vector3d(x, y - BOX / 2, z)
        if (!first) {
            user.writePacket(WrapperPlayServerEntityTeleport(pointer, at, 0f, 0f, false))
            return
        }
        user.writePacket(WrapperPlayServerSpawnEntity(pointer, Optional.of(UUID.randomUUID()), EntityTypes.INTERACTION, at, 0f, 0f, 0f, 0, Optional.empty()))
        val data = listOf<EntityData<*>>(
            EntityData(WIDTH, EntityDataTypes.FLOAT, BOX),
            EntityData(HEIGHT, EntityDataTypes.FLOAT, BOX),
            EntityData(RESPONSE, EntityDataTypes.BOOLEAN, true),
        )
        user.writePacket(WrapperPlayServerEntityMetadata(pointer, data))
    }

    override fun unpoint() = destroy(intArrayOf(pointer))

    override fun flush() = user.flushPackets()

    override fun later(task: Runnable) = ChannelHelper.runInEventLoop(user.channel, task)

    private companion object {
        const val BOX = 0.5f
        const val WIDTH = 8
        const val HEIGHT = 9
        const val RESPONSE = 10
    }
}
