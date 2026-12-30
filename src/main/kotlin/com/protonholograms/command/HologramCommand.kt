package com.protonholograms.command

import com.protonholograms.display.Action
import com.protonholograms.display.HologramLines
import com.protonholograms.display.HologramStore
import com.protonholograms.display.HologramText
import com.protonholograms.display.Holograms
import com.protonholograms.display.Pages
import com.protonholograms.display.Style
import io.fairyproject.bukkit.command.event.BukkitCommandContext
import io.fairyproject.command.BaseCommand
import io.fairyproject.command.CommandContext
import io.fairyproject.command.annotation.Arg
import io.fairyproject.command.annotation.Command
import io.fairyproject.command.annotation.Wildcard
import io.fairyproject.container.InjectableComponent
import org.bukkit.Location
import org.bukkit.command.CommandSender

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
                    HologramStore.Created.BAD_TEXT -> "Hologram $name was not placed. ${why(holograms.refusal(text))}"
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
        val text = typed(context, 1)
        reline(context, name, { if (it.size == 1) listOf(text) else null }, "Put the text after the name.", { where, _ -> "$where now shows the new text." }) { where, lines ->
            "$where has $lines lines, so say which one to change with /ph setline $name <line> <text>. See them with /ph lines $name."
        }
    }

    @Command(value = ["addline"], permissionNode = "protonholograms.admin.edit")
    fun addLine(context: BukkitCommandContext, @Arg("name") name: String, @Wildcard @Arg(value = "text", defaultValue = " ") firstWord: String) {
        val text = typed(context, 1)
        reline(context, name, { HologramLines.add(it, text) }, null, { where, lines -> "$where now has ${counted(lines, "line")}." }) { where, _ -> where }
    }

    @Command(value = ["setline"], permissionNode = "protonholograms.admin.edit")
    fun setLine(context: BukkitCommandContext, @Arg("name") name: String, @Arg("line") line: Int, @Wildcard @Arg(value = "text", defaultValue = " ") firstWord: String) {
        val text = typed(context, 2)
        reline(context, name, { HologramLines.set(it, line, text) }, null, { where, _ -> "$where now shows the new text on line $line." }) { where, lines -> wrong(where, "line", lines, lines) }
    }

    @Command(value = ["insertline"], permissionNode = "protonholograms.admin.edit")
    fun insertLine(context: BukkitCommandContext, @Arg("name") name: String, @Arg("line") line: Int, @Wildcard @Arg(value = "text", defaultValue = " ") firstWord: String) {
        val text = typed(context, 2)
        reline(context, name, { HologramLines.insert(it, line, text) }, null, { where, lines -> "$where has the new text on line $line and now has ${counted(lines, "line")}." }) { where, lines -> wrong(where, "line", lines, lines + 1) }
    }

    @Command(value = ["removeline"], permissionNode = "protonholograms.admin.edit")
    fun removeLine(context: BukkitCommandContext, @Arg("name") name: String, @Arg("line") line: Int) {
        reline(context, name, { HologramLines.remove(it, line) }, null, { where, lines -> "$where lost line $line and now has ${counted(lines, "line")}." }) { where, lines -> wrong(where, "line", lines, lines) }
    }

    @Command(value = ["moveline"], permissionNode = "protonholograms.admin.edit")
    fun moveLine(context: BukkitCommandContext, @Arg("name") name: String, @Arg("from") from: Int, @Arg("to") to: Int) {
        reline(context, name, { HologramLines.move(it, from, to) }, null, { where, _ -> "$where now has its line $from as line $to." }) { where, lines -> wrong(where, "line", lines, lines) }
    }

    @Command(value = ["addpage"], permissionNode = "protonholograms.admin.edit")
    fun addPage(context: BukkitCommandContext, @Arg("name") name: String, @Wildcard @Arg("text") firstWord: String) {
        val text = typed(context, 1)
        repage(context, name, { it.add(listOf(text)) }, "Put the first line of the page after the name.") { "Hologram $name now has ${counted(it, "page")}. Add lines to the new one with /ph addline $name:$it <text>." }
    }

    @Command(value = ["removepage"], permissionNode = "protonholograms.admin.edit")
    fun removePage(context: BukkitCommandContext, @Arg("name") name: String, @Arg("page") page: Int) {
        repage(context, name, { it.remove(page) }, null) { "Hologram $name lost page $page and now has ${counted(it, "page")}." }
    }

    @Command(value = ["movepage"], permissionNode = "protonholograms.admin.edit")
    fun movePage(context: BukkitCommandContext, @Arg("name") name: String, @Arg("from") from: Int, @Arg("to") to: Int) {
        repage(context, name, { it.move(from, to) }, null) { "Hologram $name now has its page $from as page $to." }
    }

    @Command(value = ["turn"], permissionNode = "protonholograms.admin.edit")
    fun turn(context: BukkitCommandContext, @Arg("name") name: String, @Arg("turn") word: String) {
        val seconds = when (word.lowercase()) {
            "click" -> 0
            "none" -> Pages.NEVER
            else -> word.toIntOrNull()?.takeIf { it in 1..Pages.MOST_SECONDS }
        }
        if (seconds == null) {
            context.sender.sendMessage("Pages turn with click, not at all with none, or by themselves after a number of seconds from 1 to ${Pages.MOST_SECONDS}.")
            return
        }
        repage(context, name, { it.copy(seconds = seconds) }, null) {
            when (seconds) {
                0 -> "Hologram $name now turns its pages when a player clicks it."
                Pages.NEVER -> "Hologram $name no longer turns its pages, so players see page 1."
                else -> "Hologram $name now turns its pages every ${counted(seconds, "second")}."
            }
        }
    }

    @Command(value = ["addclick"], permissionNode = "protonholograms.admin.click")
    fun addClick(context: BukkitCommandContext, @Arg("name") name: String, @Wildcard @Arg("click") firstWord: String) {
        val action = try {
            Action.of(typed(context, 1))
        } catch (e: IllegalArgumentException) {
            context.sender.sendMessage("Hologram $name keeps its clicks, because ${e.message}. A click is command, console, message, teleport, server, sound or page and what comes after it, with left, right, line 2 or page 2 in front when it is only for that.")
            return
        }
        repage(context, name, { it.copy(clicks = it.clicks + action) }, null) { "A click on hologram $name now also does this. See all of it with /ph clicks $name." }
    }

    @Command(value = ["removeclick"], permissionNode = "protonholograms.admin.click")
    fun removeClick(context: BukkitCommandContext, @Arg("name") name: String, @Arg("number") number: Int) {
        val known = holograms.pages(name)?.clicks
        if (known != null && number !in 1..known.size) {
            context.sender.sendMessage(if (known.isEmpty()) "A click on hologram $name does nothing of its own yet." else wrong("Hologram $name", "click", known.size, known.size))
            return
        }
        val gone = known?.get(number - 1)
        repage(context, name, { now -> if (now.clicks.getOrNull(number - 1) == gone) now.copy(clicks = now.clicks.filterIndexed { at, _ -> at != number - 1 }) else now }, null) { "A click on hologram $name no longer does that." }
    }

    @Command(value = ["clicks"], permissionNode = "protonholograms.admin.click")
    fun clicks(context: BukkitCommandContext, @Arg("name") name: String) {
        val sender = context.sender
        val pages = holograms.pages(name)
        when {
            pages == null -> sender.sendMessage("There is no hologram named $name.")
            pages.clicks.isEmpty() -> sender.sendMessage("A click on hologram $name does nothing of its own yet.")
            else -> {
                sender.sendMessage("Hologram $name has ${counted(pages.clicks.size, "click")}.")
                pages.clicks.forEachIndexed { at, click -> sender.sendMessage("${at + 1}. ${click.key} ${click.what}") }
            }
        }
    }

    @Command(value = ["lines"], permissionNode = "protonholograms.admin.edit")
    fun lines(context: BukkitCommandContext, @Arg("name") name: String, @Arg(value = "part", defaultValue = "1") part: Int) {
        val sender = context.sender
        val target = Target.of(name)
        val pages = holograms.pages(target.name)
        val lines = pages?.all?.getOrNull(target.page - 1)
        if (pages == null) {
            sender.sendMessage("There is no hologram named $name.")
            return
        }
        if (lines == null) {
            sender.sendMessage(wrong("Hologram ${target.name}", "page", pages.size, pages.size))
            return
        }
        val parts = (lines.size + PAGE - 1) / PAGE
        val shown = part.coerceIn(1, parts)
        sender.sendMessage("${if (pages.size > 1) "Page ${target.page} of ${pages.size} of hologram ${target.name}" else target.where} has ${counted(lines.size, "line")}.")
        for (at in (shown - 1) * PAGE until minOf(shown * PAGE, lines.size)) {
            val line = lines[at]
            sender.sendMessage("${at + 1}. ${if (line.isBlank()) "(empty)" else if (line.length > PREVIEW) line.take(PREVIEW) + "..." else line}")
        }
        if (shown < parts) sender.sendMessage("More lines with /ph lines $name ${shown + 1}")
        if (target.page < pages.size) sender.sendMessage("Next page with /ph lines ${target.name}:${target.page + 1}")
    }

    private class Target(val name: String, val page: Int, val where: String) {

        companion object {
            fun of(typed: String): Target {
                val page = typed.substringAfterLast(':', "").toIntOrNull()
                val name = typed.substringBeforeLast(':')
                return if (page == null) Target(typed, 1, "Hologram $typed") else Target(name, page, "Page $page of hologram $name")
            }
        }
    }

    private fun reline(
        context: BukkitCommandContext,
        name: String,
        change: (List<String>) -> List<String>?,
        emptyHint: String?,
        changed: (String, Int) -> String,
        noSuchLine: (String, Int) -> String,
    ) {
        val target = Target.of(name)
        if (supported(context)) holograms.reline(target.name, target.page, change, answer(context, target, emptyHint, changed, noSuchLine))
    }

    private fun repage(context: BukkitCommandContext, name: String, change: (Pages) -> Pages?, emptyHint: String?, changed: (Int) -> String) {
        val target = Target(name, 1, "Hologram $name")
        if (supported(context)) holograms.repage(name, change, answer(context, target, emptyHint, { _, pages -> changed(pages) }, { where, _ -> where }))
    }

    private fun supported(context: BukkitCommandContext): Boolean {
        if (!holograms.supported()) context.sender.sendMessage("This server version cannot show floating text yet.")
        return holograms.supported()
    }

    private fun answer(
        context: BukkitCommandContext,
        target: Target,
        emptyHint: String?,
        changed: (String, Int) -> String,
        noSuchLine: (String, Int) -> String,
    ): (HologramStore.Relined) -> Unit {
        val sender = context.sender
        val where = target.where
        return { result ->
            sender.sendMessage(
                when (result) {
                    is HologramStore.Relined.Changed -> changed(where, result.count)
                    HologramStore.Relined.Unchanged -> "$where already looks like that."
                    HologramStore.Relined.NotFound -> "There is no hologram named ${target.name}."
                    HologramStore.Relined.NotSaved -> "$where could not be saved, so it keeps its old text. The console has the reason."
                    is HologramStore.Relined.NoSuchPage -> wrong("Hologram ${target.name}", "page", result.pages, result.pages)
                    is HologramStore.Relined.NoSuchLine -> noSuchLine(where, result.lines)
                    is HologramStore.Relined.BadText -> when {
                        result.refusal != HologramText.Refusal.Blank -> "$where keeps its old text. ${why(result.refusal)}"
                        emptyHint != null -> "$where keeps its old text. The text is empty. $emptyHint"
                        else -> "$where keeps its old text, because it would have nothing left to show. Use /ph delete ${target.name} to remove the whole hologram."
                    }
                }
            )
        }
    }

    private fun counted(count: Int, what: String): String = if (count == 1) "1 $what" else "$count ${what}s"

    private fun wrong(where: String, what: String, count: Int, last: Int): String =
        "$where has ${counted(count, what)}, so the $what is ${if (last == 1) "1" else "a number from 1 to $last"}."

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

    @Command(value = ["distance"], permissionNode = "protonholograms.admin.look")
    fun distance(context: BukkitCommandContext, @Arg("name") name: String, @Arg("blocks") word: String) {
        val usual = word.equals("default", ignoreCase = true)
        val blocks = word.toIntOrNull()?.takeIf { it in Style.MIN_DISTANCE..Style.MAX_DISTANCE }
        if (!usual && blocks == null) {
            context.sender.sendMessage("The distance is default, or a number of blocks from ${Style.MIN_DISTANCE} to ${Style.MAX_DISTANCE}.")
            return
        }
        restyle(context, name, null, { it.copy(distance = blocks) }, "Hologram $name is now seen from ${if (usual) "the default distance" else "$blocks blocks away"}.")
    }

    @Command(value = ["permission"], permissionNode = "protonholograms.admin.look")
    fun permission(context: BukkitCommandContext, @Arg("name") name: String, @Arg("permission") word: String) {
        val everyone = word.equals("none", ignoreCase = true)
        val permission = if (everyone) null else Style.permission(word)
        if (!everyone && permission == null) {
            context.sender.sendMessage("The permission is none, or a name like shop.vip.")
            return
        }
        restyle(context, name, null, { it.copy(permission = permission) }, if (everyone) "Everyone sees hologram $name now." else "Only players with $permission see hologram $name now.")
    }

    @Command(value = ["import"], permissionNode = "protonholograms.admin.import")
    fun bring(context: BukkitCommandContext, @Arg(value = "plugin", defaultValue = "?") plugin: String) {
        if (!supported(context)) return
        val sender = context.sender
        holograms.imports { found ->
            val source = found.counts.keys.firstOrNull { it.equals(plugin, ignoreCase = true) }
            if (source != null) return@imports bring(sender, source)
            found.notes.forEach(sender::sendMessage)
            sender.sendMessage(
                if (found.counts.isEmpty()) "There is nothing to bring over. Holograms can come from ${holograms.importable.joinToString(", ")}."
                else "Holograms found from ${found.counts.entries.joinToString(", ") { "${it.key} (${it.value})" }}. Bring them over with /ph import ${found.counts.keys.first()}."
            )
        }
    }

    private fun bring(sender: CommandSender, source: String) = holograms.bring(source) { added, notes ->
        notes.take(PAGE).forEach(sender::sendMessage)
        if (notes.size > PAGE) sender.sendMessage("The console has the other ${counted(notes.size - PAGE, "note")}.")
        sender.sendMessage("Brought over ${counted(added, "hologram")} from $source. Its files were not changed, so take $source out when you are happy, or both show.")
    }

    @Command(value = ["hide"], permissionNode = "protonholograms.hide")
    fun hide(context: BukkitCommandContext) = hide(context, true, "You no longer see any holograms. Bring them back with /ph show.")

    @Command(value = ["show"], permissionNode = "protonholograms.hide")
    fun show(context: BukkitCommandContext) = hide(context, false, "You see holograms again.")

    private fun hide(context: BukkitCommandContext, off: Boolean, done: String) {
        if (!context.isPlayer) {
            context.sender.sendMessage("Only a player can hide holograms, and only for themselves.")
            return
        }
        holograms.hide(context.player, off)
        context.sender.sendMessage(done)
    }

    override fun canAccess(context: CommandContext): Boolean =
        super.canAccess(context) || context.hasPermission("protonholograms.hide")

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

    private fun why(refusal: HologramText.Refusal?): String = when (refusal) {
        is HologramText.Refusal.Unsupported -> {
            val one = refusal.tags.size == 1
            "Holograms cannot use ${HologramText.describe(refusal.tags)}. Nobody can click or hover a hologram, and ${if (one) "this tag" else "these tags"} can disconnect players on some game versions. Take ${if (one) "it" else "them"} out and try again."
        }
        is HologramText.Refusal.TooLong -> "The text is too long. One part of it is ${refusal.bytes} bytes and the game allows ${HologramText.MAX_PART_BYTES} in one part."
        is HologramText.Refusal.Unusable -> "The game cannot use that, ${refusal.reason}."
        is HologramText.Refusal.Unreadable -> "The text cannot be read, ${refusal.reason}."
        HologramText.Refusal.TooDeep -> "The text has more than ${HologramText.MAX_DEPTH} tags inside each other, and that can disconnect players. Close some of them earlier."
        HologramText.Refusal.TooBig -> "The text is more than the game can receive at once. Make it shorter or use fewer colours."
        HologramText.Refusal.Blank -> "The text is empty. Put the text after the name."
        null -> "The text could not be used."
    }

    private companion object {
        const val PAGE = 20
        const val PREVIEW = 60
    }
}
