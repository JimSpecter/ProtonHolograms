package com.protonholograms.command

import com.protonholograms.display.HologramStore
import com.protonholograms.display.HologramText
import com.protonholograms.display.Holograms
import com.protonholograms.display.Style
import io.fairyproject.bukkit.command.event.BukkitCommandContext
import io.fairyproject.command.BaseCommand
import io.fairyproject.command.annotation.Arg
import io.fairyproject.command.annotation.Command
import io.fairyproject.command.annotation.Wildcard
import io.fairyproject.container.InjectableComponent
import org.bukkit.Location

@InjectableComponent
@Command(value = ["ph", "protonholograms", "holo", "hologram"], permissionNode = "protonholograms.use")
class HologramCommand(private val holograms: Holograms) : BaseCommand() {

    @Command(value = ["create"], permissionNode = "protonholograms.admin.create")
    fun create(context: BukkitCommandContext, @Arg("name") name: String, @Wildcard @Arg("text") firstWord: String) {
        if (!context.isPlayer) {
            context.sender.sendMessage("Only a player can place a hologram, since it appears where you stand.")
            return
        }
        if (!holograms.supported()) {
            context.sender.sendMessage("This server version cannot show floating text yet.")
            return
        }
        val sender = context.sender
        val text = typed(context, 1)
        holograms.create(name, context.player.location, text) { result ->
            sender.sendMessage(
                when (result) {
                    HologramStore.Created.PLACED -> "Hologram $name placed where you stand."
                    HologramStore.Created.NOT_SAVED -> "Hologram $name could not be saved, so it was not placed. The console has the reason."
                    HologramStore.Created.NAME_TAKEN -> "A hologram named $name already exists."
                    HologramStore.Created.FILE_IN_THE_WAY -> "Hologram $name was not placed, because the holograms folder already has a file for that name. The console says what to do."
                    HologramStore.Created.BAD_NAME -> "Hologram names can use letters, numbers, dashes and underscores, up to 32 characters."
                    HologramStore.Created.RESERVED_NAME -> "$name is a name Windows keeps for itself, so the hologram file could not be saved on Windows servers. Pick another name."
                    HologramStore.Created.BAD_TEXT -> "Hologram $name was not placed. ${refused(text)}"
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
                    HologramStore.Deleted.DELETED -> "Hologram $name deleted."
                    HologramStore.Deleted.NOT_FOUND -> "There is no hologram named $name."
                    HologramStore.Deleted.NOT_DELETED -> "Hologram $name could not be deleted. The console has the reason."
                }
            )
        }
    }

    @Command(value = ["edit"], permissionNode = "protonholograms.admin.edit")
    fun edit(context: BukkitCommandContext, @Arg("name") name: String, @Wildcard @Arg("text") firstWord: String) {
        if (!holograms.supported()) {
            context.sender.sendMessage("This server version cannot show floating text yet.")
            return
        }
        val sender = context.sender
        val text = typed(context, 1)
        holograms.edit(name, text) { result ->
            sender.sendMessage(
                when (result) {
                    HologramStore.Edited.EDITED -> "Hologram $name now shows the new text."
                    HologramStore.Edited.UNCHANGED -> "Hologram $name already shows that text."
                    HologramStore.Edited.NOT_FOUND -> "There is no hologram named $name."
                    HologramStore.Edited.NOT_SAVED -> "Hologram $name could not be saved, so it keeps its old text. The console has the reason."
                    HologramStore.Edited.MANY_LINES -> "Hologram $name has more than one line. Change them in its file and use /ph reload."
                    HologramStore.Edited.BAD_TEXT -> "Hologram $name keeps its old text. ${refused(text)}"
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
                    HologramStore.Moved.MOVED -> "Hologram $name moved to where you stand."
                    HologramStore.Moved.NOT_FOUND -> "There is no hologram named $name."
                    HologramStore.Moved.NOT_SAVED -> "Hologram $name could not be saved, so it stays where it was. The console has the reason."
                }
            )
        }
    }

    @Command(value = ["facing"], permissionNode = "protonholograms.admin.look")
    fun facing(context: BukkitCommandContext, @Arg("name") name: String, @Arg("facing") word: String) {
        val facing = Style.Facing.of(word)
        if (facing == null) {
            context.sender.sendMessage("A hologram can face center (always toward you), fixed (one way), vertical (turns side to side) or horizontal (tilts up and down).")
            return
        }
        val here = if (facing == Style.Facing.FIXED && context.isPlayer) context.player.location else null
        val done = if (here != null) "Hologram $name now stays facing the way you face." else "Hologram $name now faces ${facing.word}."
        restyle(context, name, here, { it.copy(facing = facing) }, done)
    }

    @Command(value = ["background"], permissionNode = "protonholograms.admin.look")
    fun background(context: BukkitCommandContext, @Arg("name") name: String, @Arg("background") word: String) {
        val background = Style.background(word).getOrElse {
            context.sender.sendMessage("A background is default, none, a colour like #FF0000, or a colour with see-through like #80FF0000.")
            return
        }
        restyle(context, name, null, { it.copy(background = background) }, "Hologram $name now has the background ${Style.backgroundWord(background)}.")
    }

    @Command(value = ["shadow"], permissionNode = "protonholograms.admin.look")
    fun shadow(context: BukkitCommandContext, @Arg("name") name: String, @Arg("shadow") word: String) {
        val shadow = when (word.lowercase()) {
            "on" -> true
            "off" -> false
            else -> {
                context.sender.sendMessage("The text shadow is on or off.")
                return
            }
        }
        restyle(context, name, null, { it.copy(shadow = shadow) }, "Hologram $name now has its text shadow ${if (shadow) "on" else "off"}.")
    }

    @Command(value = ["size"], permissionNode = "protonholograms.admin.look")
    fun size(context: BukkitCommandContext, @Arg("name") name: String, @Arg("size") word: String) {
        val size = word.toDoubleOrNull()?.let(Style::size)
        if (size == null) {
            context.sender.sendMessage("The size is a number from ${Style.MIN_SIZE} to ${Style.MAX_SIZE.toInt()}, where 1 is normal.")
            return
        }
        restyle(context, name, null, { it.copy(size = size) }, "Hologram $name is now size ${word.trim()}.")
    }

    private fun restyle(context: BukkitCommandContext, name: String, here: Location?, change: (Style) -> Style, changed: String) {
        if (!holograms.supported()) {
            context.sender.sendMessage("This server version cannot show floating text yet.")
            return
        }
        val sender = context.sender
        holograms.restyle(name, here, change) { result ->
            sender.sendMessage(
                when (result) {
                    HologramStore.Restyled.CHANGED -> changed
                    HologramStore.Restyled.UNCHANGED -> "Hologram $name already looks like that."
                    HologramStore.Restyled.NOT_FOUND -> "There is no hologram named $name."
                    HologramStore.Restyled.NOT_SAVED -> "Hologram $name could not be saved, so it keeps its old look. The console has the reason."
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
            if (!r.read) {
                sender.sendMessage("The hologram files could not be read, so nothing changed. The console has the reason.")
            } else {
                sender.sendMessage("Reloaded the hologram files. ${r.added} added, ${r.removed} removed, ${r.retexted} with new text or look and ${r.moved} moved.")
                if (r.renamed.isNotEmpty()) sender.sendMessage("Took the new capital letters of ${r.renamed.joinToString(", ")} from the file names.")
                if (r.broken.isNotEmpty()) sender.sendMessage("Kept the last good version of ${r.broken.joinToString(", ")}, because the file is broken. The console has the reason.")
            }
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

    private fun typed(context: BukkitCommandContext, from: Int): String = context.args.drop(from).joinToString(" ").trim()

    private fun refused(text: String): String = when (val refusal = HologramText.refusal(text)) {
        is HologramText.Refusal.Unsupported -> {
            val one = refusal.tags.size == 1
            "Holograms cannot use ${HologramText.describe(refusal.tags)}. Nobody can click or hover a hologram, and ${if (one) "this tag" else "these tags"} can disconnect players on some game versions. Take ${if (one) "it" else "them"} out and try again."
        }
        is HologramText.Refusal.TooLong -> "The text is too long. One part of it is ${refusal.bytes} bytes and the game allows ${HologramText.MAX_PART_BYTES} in one part."
        is HologramText.Refusal.Unreadable -> "The text cannot be read, ${refusal.reason}."
        HologramText.Refusal.TooDeep -> "The text has more than ${HologramText.MAX_DEPTH} tags inside each other, and that can disconnect players. Close some of them earlier."
        HologramText.Refusal.TooBig -> "The text is more than the game can receive at once. Make it shorter or use fewer colours."
        HologramText.Refusal.Blank -> "The text is empty. Put the text after the name."
        null -> "The text could not be used."
    }

    private companion object {
        const val PAGE = 20
    }
}
