package com.protonholograms.display

import com.github.retrooper.packetevents.PacketEvents
import com.github.retrooper.packetevents.manager.server.ServerVersion

object DisplayData {

    val indices: Pair<Int, Int>? by lazy { fromServer() ?: fromVersion() }

    private fun fromServer(): Pair<Int, Int>? = try {
        val display = Class.forName("net.minecraft.world.entity.Display")
        val textDisplay = Class.forName("net.minecraft.world.entity.Display\$TextDisplay")
        accessorId(textDisplay, "DATA_TEXT_ID") to accessorId(display, "DATA_BILLBOARD_RENDER_CONSTRAINTS_ID")
    } catch (e: ReflectiveOperationException) {
        null
    }

    private fun fromVersion(): Pair<Int, Int>? {
        val version = PacketEvents.getAPI().serverManager.version
        return when {
            version.isNewerThanOrEquals(ServerVersion.V_1_20_2) -> 23 to 15
            version.isNewerThanOrEquals(ServerVersion.V_1_19_4) -> 22 to 14
            else -> null
        }
    }

    private fun accessorId(owner: Class<*>, name: String): Int {
        val field = owner.getDeclaredField(name)
        field.isAccessible = true
        val accessor = field.get(null)
        return accessor.javaClass.getMethod("id").invoke(accessor) as Int
    }
}
