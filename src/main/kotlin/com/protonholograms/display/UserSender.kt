package com.protonholograms.display

import com.github.retrooper.packetevents.netty.channel.ChannelHelper
import com.github.retrooper.packetevents.protocol.ConnectionState
import com.github.retrooper.packetevents.protocol.player.User
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities
import io.github.retrooper.packetevents.util.SpigotReflectionUtil

abstract class UserSender(protected val user: User) : Viewer.Sender {

    val pointer = SpigotReflectionUtil.generateEntityId()

    override fun ready(): Boolean = user.encoderState == ConnectionState.PLAY && ChannelHelper.isOpen(user.channel)

    override fun unpoint() = remove(pointer)

    override fun flush() = user.flushPackets()

    override fun later(task: Runnable) = ChannelHelper.runInEventLoop(user.channel, task)

    protected fun remove(vararg ids: Int) = user.writePacket(WrapperPlayServerDestroyEntities(*ids))
}
