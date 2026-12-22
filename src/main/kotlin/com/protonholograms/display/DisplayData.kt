package com.protonholograms.display

import com.github.retrooper.packetevents.PacketEvents
import com.github.retrooper.packetevents.manager.server.ServerVersion

object DisplayData {

    class Indices(val text: Int, val billboard: Int, val width: Int, val height: Int)

    val indices: Indices? by lazy { fromServer() ?: fromVersion() }

    private fun fromServer(): Indices? = try {
        val display = Class.forName("net.minecraft.world.entity.Display")
        val textDisplay = Class.forName("net.minecraft.world.entity.Display\$TextDisplay")
        Indices(
            accessorId(textDisplay, "DATA_TEXT_ID"),
            accessorId(display, "DATA_BILLBOARD_RENDER_CONSTRAINTS_ID"),
            accessorId(display, "DATA_WIDTH_ID"),
            accessorId(display, "DATA_HEIGHT_ID"),
        )
    } catch (e: ReflectiveOperationException) {
        null
    }

    private fun fromVersion(): Indices? {
        val version = PacketEvents.getAPI().serverManager.version
        return when {
            version.isNewerThanOrEquals(ServerVersion.V_1_20_2) -> Indices(23, 15, 20, 21)
            version.isNewerThanOrEquals(ServerVersion.V_1_19_4) -> Indices(22, 14, 19, 20)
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
