package com.protonholograms.command

import com.protonholograms.display.Holograms
import io.fairyproject.bukkit.command.event.BukkitCommandContext
import io.fairyproject.command.BaseCommand
import io.fairyproject.command.annotation.Arg
import io.fairyproject.command.annotation.Command
import io.fairyproject.command.annotation.Wildcard
import io.fairyproject.container.InjectableComponent

@InjectableComponent
@Command(value = ["ph", "protonholograms", "holo", "hologram"], permissionNode = "protonholograms.use")
class HologramCommand(private val holograms: Holograms) : BaseCommand() {

    @Command(value = ["create"], permissionNode = "protonholograms.admin.create")
    fun create(context: BukkitCommandContext, @Arg("name") name: String, @Wildcard @Arg("text") text: String) {
        if (!context.isPlayer) {
            context.sender.sendMessage("Only a player can place a hologram, since it appears where you stand.")
            return
        }
        if (!holograms.supported()) {
            context.sender.sendMessage("This server version cannot show floating text yet.")
            return
        }
        val sender = context.sender
        holograms.create(name, context.player.location, text) { result ->
            sender.sendMessage(
                when (result) {
                    Holograms.Created.PLACED -> "Hologram $name placed where you stand."
                    Holograms.Created.NOT_SAVED -> "Hologram $name could not be saved, so it was not placed. The console has the reason."
                    Holograms.Created.NAME_TAKEN -> "A hologram named $name already exists."
                    Holograms.Created.BAD_NAME -> "Hologram names can use letters, numbers, dashes and underscores, up to 32 characters."
                    Holograms.Created.RESERVED_NAME -> "$name is a name Windows keeps for itself, so the hologram file could not be saved on Windows servers. Pick another name."
                }
            )
        }
    }
}
