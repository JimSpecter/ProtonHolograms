package com.protonholograms.command

import com.protonholograms.display.HologramText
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
                    Holograms.Created.BAD_TEXT -> "Hologram $name was not placed. ${refused(text)}"
                }
            )
        }
    }

    @Command(value = ["delete"], permissionNode = "protonholograms.admin.delete")
    fun delete(context: BukkitCommandContext, @Arg("name") name: String) {
        val sender = context.sender
        holograms.delete(name) { result ->
            sender.sendMessage(
                when (result) {
                    Holograms.Deleted.DELETED -> "Hologram $name deleted."
                    Holograms.Deleted.NOT_FOUND -> "There is no hologram named $name."
                    Holograms.Deleted.BUSY -> "Hologram $name is still being saved or deleted. Try again in a moment."
                    Holograms.Deleted.NOT_DELETED -> "Hologram $name could not be deleted. The console has the reason."
                }
            )
        }
    }

    @Command(value = ["edit"], permissionNode = "protonholograms.admin.edit")
    fun edit(context: BukkitCommandContext, @Arg("name") name: String, @Wildcard @Arg("text") text: String) {
        if (!holograms.supported()) {
            context.sender.sendMessage("This server version cannot show floating text yet.")
            return
        }
        val sender = context.sender
        holograms.edit(name, text) { result ->
            sender.sendMessage(
                when (result) {
                    Holograms.Edited.EDITED -> "Hologram $name now shows the new text."
                    Holograms.Edited.UNCHANGED -> "Hologram $name already shows that text."
                    Holograms.Edited.NOT_FOUND -> "There is no hologram named $name."
                    Holograms.Edited.BUSY -> "Hologram $name is still being saved or deleted. Try again in a moment."
                    Holograms.Edited.NOT_SAVED -> "Hologram $name could not be saved, so it keeps its old text. The console has the reason."
                    Holograms.Edited.BAD_TEXT -> "Hologram $name keeps its old text. ${refused(text)}"
                }
            )
        }
    }

    @Command(value = ["move"], permissionNode = "protonholograms.admin.move")
    fun move(context: BukkitCommandContext, @Arg("name") name: String) {
        if (!context.isPlayer) {
            context.sender.sendMessage("Only a player can move a hologram, since it moves to where you stand.")
            return
        }
        if (!holograms.supported()) {
            context.sender.sendMessage("This server version cannot show floating text yet.")
            return
        }
        val sender = context.sender
        holograms.move(name, context.player.location) { result ->
            sender.sendMessage(
                when (result) {
                    Holograms.Moved.MOVED -> "Hologram $name moved to where you stand."
                    Holograms.Moved.NOT_FOUND -> "There is no hologram named $name."
                    Holograms.Moved.BUSY -> "Hologram $name is still being saved or deleted. Try again in a moment."
                    Holograms.Moved.NOT_SAVED -> "Hologram $name could not be saved, so it stays where it was. The console has the reason."
                }
            )
        }
    }

    @Command(value = ["reload"], permissionNode = "protonholograms.admin.reload")
    fun reload(context: BukkitCommandContext) {
        if (!holograms.supported()) {
            context.sender.sendMessage("This server version cannot show floating text yet.")
            return
        }
        val sender = context.sender
        holograms.reload { r ->
            sender.sendMessage("Reloaded the hologram files. ${r.added} added, ${r.removed} removed, ${r.retexted} with new text and ${r.moved} moved.")
            if (r.broken.isNotEmpty()) sender.sendMessage("Kept the last good version of ${r.broken.joinToString(", ")}, because the file is broken. The console has the reason.")
            if (r.busy.isNotEmpty()) sender.sendMessage("Skipped ${r.busy.joinToString(", ")}, because a save was still running. Reload again in a moment.")
        }
    }

    @Command(value = ["list"], permissionNode = "protonholograms.use")
    fun list(context: BukkitCommandContext, @Arg(value = "page", defaultValue = "1") page: Int) {
        val names = holograms.names()
        if (names.isEmpty()) {
            context.sender.sendMessage("There are no holograms yet.")
            return
        }
        val pages = (names.size + PAGE - 1) / PAGE
        val shown = page.coerceIn(1, pages)
        val from = (shown - 1) * PAGE
        val to = minOf(from + PAGE, names.size)
        context.sender.sendMessage("Holograms ${from + 1} to $to of ${names.size}: ${names.subList(from, to).joinToString(", ")}")
        if (shown < pages) context.sender.sendMessage("Page $shown of $pages. Next page: /ph list ${shown + 1}")
    }

    private fun refused(text: String): String = when (val refusal = HologramText.refusal(text)) {
        is HologramText.Refusal.Unsupported -> {
            val one = refusal.tags.size == 1
            "Holograms cannot use ${HologramText.describe(refusal.tags)}. Nobody can click or hover a hologram, and ${if (one) "this tag" else "these tags"} can disconnect players on some game versions. Take ${if (one) "it" else "them"} out and try again."
        }
        is HologramText.Refusal.TooLong -> "The text is too long. One part of it is ${refusal.bytes} bytes and the game allows ${HologramText.MAX_PART_BYTES} in one part."
        HologramText.Refusal.Blank -> "The text is empty. Put the text after the name, with one space between them."
        null -> "The text could not be used."
    }

    private companion object {
        const val PAGE = 20
    }
}
