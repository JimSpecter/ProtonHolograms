package com.protonholograms.display

import com.github.retrooper.packetevents.netty.channel.ChannelHelper
import com.github.retrooper.packetevents.protocol.ConnectionState
import com.github.retrooper.packetevents.protocol.player.User
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities

class UserSender(private val user: User) : Viewer.Sender {

    override fun ready(): Boolean = user.encoderState == ConnectionState.PLAY && ChannelHelper.isOpen(user.channel)

    override fun spawn(line: TextLine, look: TextLine.Look, place: TextLine.Place) = line.spawn(user, look, place)

    override fun update(line: TextLine, look: TextLine.Look) = line.update(user, look)

    override fun teleport(line: TextLine, place: TextLine.Place) = line.teleport(user, place)

    override fun destroy(ids: IntArray) = user.writePacket(WrapperPlayServerDestroyEntities(*ids))

    override fun flush() = user.flushPackets()

    override fun later(task: Runnable) = ChannelHelper.runInEventLoop(user.channel, task)
}
