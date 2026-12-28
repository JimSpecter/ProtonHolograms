package com.protonholograms.display

import com.github.retrooper.packetevents.event.PacketListenerAbstract
import com.github.retrooper.packetevents.event.PacketListenerPriority
import com.github.retrooper.packetevents.event.PacketReceiveEvent
import com.github.retrooper.packetevents.protocol.packettype.PacketType
import com.github.retrooper.packetevents.protocol.player.InteractionHand
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientAttack
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity.InteractAction
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class Clicks : PacketListenerAbstract(PacketListenerPriority.LOW) {

    enum class Click(val pages: Int) { LEFT(-1), RIGHT(1) }

    private class Pointer(val id: Int, @Volatile var click: Click? = null)

    private val pointers = ConcurrentHashMap<UUID, Pointer>()

    fun watch(player: UUID, pointer: Int) {
        pointers[player] = Pointer(pointer)
    }

    fun forget(player: UUID) {
        pointers.remove(player)
    }

    fun take(player: UUID): Click? {
        val pointer = pointers[player] ?: return null
        return pointer.click?.also { pointer.click = null }
    }

    override fun onPacketReceive(event: PacketReceiveEvent) {
        val type = event.packetType
        if (type != PacketType.Play.Client.INTERACT_ENTITY && type != PacketType.Play.Client.ATTACK) return
        val pointer = event.user.uuid?.let(pointers::get) ?: return
        if (type == PacketType.Play.Client.ATTACK) {
            if (WrapperPlayClientAttack(event).entityId != pointer.id) return
            pointer.click = Click.LEFT
        } else {
            val packet = WrapperPlayClientInteractEntity(event)
            if (packet.entityId != pointer.id) return
            when {
                packet.action == InteractAction.ATTACK -> pointer.click = Click.LEFT
                packet.action == InteractAction.INTERACT_AT && packet.hand == InteractionHand.MAIN_HAND -> pointer.click = Click.RIGHT
            }
        }
        event.isCancelled = true
    }
}
