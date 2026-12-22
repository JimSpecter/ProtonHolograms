package com.protonholograms.display

import com.github.retrooper.packetevents.event.PacketListenerAbstract
import com.github.retrooper.packetevents.event.PacketListenerPriority
import com.github.retrooper.packetevents.event.PacketSendEvent
import com.github.retrooper.packetevents.protocol.packettype.PacketType
import java.util.UUID

class Resets(private val viewers: Map<UUID, Viewer>) : PacketListenerAbstract(PacketListenerPriority.MONITOR) {

    override fun onPacketSend(event: PacketSendEvent) {
        val type = event.packetType
        val configuration = type == PacketType.Play.Server.CONFIGURATION_START
        if (!configuration && type != PacketType.Play.Server.RESPAWN && type != PacketType.Play.Server.JOIN_GAME) return
        val viewer = event.user.uuid?.let(viewers::get) ?: return
        viewer.reset(configuration)
    }
}
