package com.protonholograms.display

import com.protonholograms.Console
import org.yaml.snakeyaml.DumperOptions
import org.yaml.snakeyaml.Yaml
import org.yaml.snakeyaml.error.MarkedYAMLException
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

class HologramFiles(
    private val folder: File,
    private val layout: Layout,
    private val report: (String) -> Unit = Console::error,
) {

    private fun yaml() = Yaml(DumperOptions().apply {
        defaultFlowStyle = DumperOptions.FlowStyle.BLOCK
        splitLines = false
    })

    enum class FolderProblem { NOT_A_FOLDER, UNREADABLE }

    class Unloadable(val name: String, val fileName: String, val reason: String)

    class Found(val holograms: List<Hologram>, val unloadable: List<Unloadable>, val problem: FolderProblem?)

    fun loadAll(): Found {
        if (folder.exists() && !folder.isDirectory) return Found(emptyList(), emptyList(), FolderProblem.NOT_A_FOLDER)
        folder.mkdirs()
        val entries = folder.listFiles() ?: return Found(emptyList(), emptyList(), FolderProblem.UNREADABLE)
        val loaded = ArrayList<Hologram>()
        val unloadable = ArrayList<Unloadable>()
        val names = HashMap<String, String>()
        for (entry in entries.sortedBy { it.name }) {
            val fileName = entry.name
            when {
                fileName.startsWith(".") -> continue
                fileName.endsWith(".yml.tmp") -> skip(fileName, "it is left from a save that did not finish")
                !fileName.endsWith(".yml") -> skip(fileName, "hologram files end in .yml")
                entry.isDirectory -> skip(fileName, "it is a folder, not a file")
                !HologramNames.valid(fileName.removeSuffix(".yml")) -> skip(fileName, "hologram names can use letters, numbers, dashes and underscores, up to 32 characters")
                else -> {
                    val first = names.putIfAbsent(fileName.lowercase(), fileName)
                    if (first != null) {
                        skip(fileName, "holograms/$first has the same name apart from capital letters")
                        continue
                    }
                    val name = fileName.removeSuffix(".yml")
                    try {
                        loaded += read(entry)
                    } catch (e: Exception) {
                        unloadable += Unloadable(name, fileName, reason(e))
                        continue
                    }
                    if (HologramNames.reserved(name)) {
                        report("ProtonHolograms loaded holograms/$fileName, but Windows keeps that name for itself, so this folder cannot move to a Windows server. Give it another name.")
                    }
                }
            }
        }
        return Found(loaded, unloadable, null)
    }

    fun save(hologram: Hologram, pages: Pages = hologram.pages, place: Part.Place = hologram.place, style: Style = hologram.style) {
        folder.mkdirs()
        val data = linkedMapOf<String, Any>(
            "world" to place.world,
            "x" to place.x,
            "y" to place.y,
            "z" to place.z,
            "yaw" to place.yaw.toDouble(),
            "facing" to style.facing.word,
            "background" to Style.backgroundWord(style.background),
            "shadow" to style.shadow,
            "size" to style.size.toDouble(),
        )
        style.distance?.let { data["distance"] = it }
        style.permission?.let { data["permission"] = it }
        if (pages.size == 1) data["lines"] = pages.all[0] else data["pages"] = pages.all
        when {
            pages.seconds == Pages.NEVER -> data["turn"] = NONE
            pages.seconds > 0 -> data["turn"] = pages.seconds
            pages.size > 1 -> data["turn"] = CLICK
        }
        if (pages.clicks.isNotEmpty()) data["click"] = pages.clicks.map { mapOf(it.key to it.what) }
        val temp = File(folder, "${hologram.name}.yml.tmp")
        temp.writeText(yaml().dump(data), Charsets.UTF_8)
        Files.move(temp.toPath(), File(folder, "${hologram.name}.yml").toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    fun existing(name: String): String? = folder.list()?.firstOrNull { it.equals("$name.yml", ignoreCase = true) }

    fun delete(hologram: Hologram) {
        Files.deleteIfExists(File(folder, "${hologram.name}.yml").toPath())
    }

    private fun skip(fileName: String, reason: String) {
        report("ProtonHolograms skipped holograms/$fileName because $reason.")
    }

    private fun read(file: File): Hologram {
        val data = file.reader(Charsets.UTF_8).use { yaml().load<Map<String, Any?>>(it) } ?: error("the file is empty")
        val pages = pages(data)
        val refused = layout.refused(pages)
        if (refused != null) {
            val line = if (refused.line == null || pages.all[refused.page - 1].size == 1) "text" else "line ${refused.line}"
            val part = if (pages.size == 1) "its $line" else "the $line of its page ${refused.page}"
            when (val refusal = refused.refusal) {
                is HologramText.Refusal.Unsupported -> error("$part uses ${HologramText.describe(refusal.tags)}, which holograms cannot use")
                is HologramText.Refusal.TooLong -> error("one part of $part is ${refusal.bytes} bytes and the game allows ${HologramText.MAX_PART_BYTES}")
                is HologramText.Refusal.Unreadable -> error("$part cannot be read, ${refusal.reason}")
                is HologramText.Refusal.Unusable -> error("$part cannot be used, ${refusal.reason}")
                HologramText.Refusal.TooDeep -> error("$part has more than ${HologramText.MAX_DEPTH} tags inside each other, which can disconnect players")
                HologramText.Refusal.TooBig -> error("$part is more than the game can receive at once")
                HologramText.Refusal.Blank -> error("$part is empty")
            }
        }
        return Hologram(
            file.name.removeSuffix(".yml"),
            data["world"] as? String ?: error("world is missing"),
            number(data, "x"),
            number(data, "y"),
            number(data, "z"),
            pages,
            style(data),
            yaw(data),
        )
    }

    private fun pages(data: Map<String, Any?>): Pages {
        val kinds = listOf("pages", "lines", "text").filter(data::containsKey)
        if (kinds.size > 1) error("it has both ${kinds[1]} and ${kinds[0]}, so keep only ${kinds[0]}")
        val turn = data["turn"]
        val seconds = when {
            turn == null || turn == CLICK -> 0
            turn == NONE -> Pages.NEVER
            turn is Int && turn in 1..Pages.MOST_SECONDS -> turn
            else -> error("turn must be click, none or a number of seconds from 1 to ${Pages.MOST_SECONDS}")
        }
        val clicks = clicks(data["click"])
        if (kinds != listOf("pages")) return Pages(listOf(lines(data["lines"] ?: data["text"], "")), seconds, clicks)
        val pages = data["pages"] as? List<*> ?: error("pages is not a list of pages")
        if (pages.isEmpty()) error("it has no pages")
        return Pages(pages.mapIndexed { at, page -> lines(page, " of page ${at + 1}") }, seconds, clicks)
    }

    private fun clicks(value: Any?): List<Action> {
        if (value == null) return emptyList()
        val entries = value as? List<*> ?: error("click is not a list of what a click does")
        return entries.mapIndexed { at, entry ->
            val written = when {
                entry is String -> entry
                entry is Map<*, *> && entry.size == 1 -> entry.entries.single().let { "${it.key} ${it.value ?: ""}" }
                else -> error("click ${at + 1} is not one thing a click does")
            }
            try {
                Action.of(written)
            } catch (e: IllegalArgumentException) {
                error("click ${at + 1} cannot be used, ${e.message}")
            }
        }
    }

    private fun lines(value: Any?, where: String): List<String> {
        val written = when (value) {
            null -> error("lines are missing$where")
            is String -> listOf(value.trimEnd('\n'))
            is List<*> -> value.mapIndexed { at, line ->
                when (line) {
                    null -> ""
                    is String -> line.trimEnd('\n')
                    else -> error("line ${at + 1}$where is not text, so put it in quotes")
                }
            }
            else -> error("the lines$where are not a list of text")
        }
        if (written.isEmpty()) error("there are no lines$where")
        return written.flatMap { it.split('\n') }
    }

    private fun reason(e: Exception): String {
        val row = (e as? MarkedYAMLException)?.problemMark?.line ?: return e.message ?: e.javaClass.simpleName
        return "row ${row + 1} of the file cannot be read, ${e.problem}. Text that starts with a sign like % or has a colon in it needs quotes"
    }

    private fun style(data: Map<String, Any?>): Style {
        val facing = optional(data, "facing", Style.Facing.CENTER) { (it as? String)?.let(Style.Facing::of) }
            ?: error("facing must be center, fixed, vertical or horizontal")
        val background = if (!data.containsKey("background")) {
            null
        } else {
            val word = data["background"] as? String ?: error(BACKGROUND)
            Style.background(word).getOrElse { error(BACKGROUND) }
        }
        val shadow = optional(data, "shadow", false) { it as? Boolean } ?: error("shadow must be true or false")
        val size = optional(data, "size", 1f) { (it as? Number)?.toDouble()?.let(Style::size) }
            ?: error("size must be a number from ${Style.MIN_SIZE} to ${Style.MAX_SIZE.toInt()}")
        val distance = optional(data, "distance", 0) { (it as? Int)?.takeIf { blocks -> blocks in Style.MIN_DISTANCE..Style.MAX_DISTANCE } }
            ?: error("distance must be a number of blocks from ${Style.MIN_DISTANCE} to ${Style.MAX_DISTANCE}")
        val permission = optional(data, "permission", "") { (it as? String)?.let(Style::permission) }
            ?: error("permission must be a name like shop.vip")
        return Style(facing, background, shadow, size, distance.takeIf { it > 0 }, permission.takeIf { it.isNotEmpty() })
    }

    private fun yaw(data: Map<String, Any?>): Float {
        if (!data.containsKey("yaw")) return 0f
        val value = (data["yaw"] as? Number)?.toDouble() ?: error("yaw is not a number")
        if (value.isNaN() || value.isInfinite()) error("yaw is not a real number")
        return (((value % 360) + 360) % 360).toFloat()
    }

    private fun <T> optional(data: Map<String, Any?>, key: String, absent: T, read: (Any?) -> T?): T? =
        if (!data.containsKey(key)) absent else read(data[key])

    private fun number(data: Map<String, Any?>, key: String): Double {
        val value = (data[key] as? Number)?.toDouble() ?: error("$key is missing or not a number")
        if (value.isNaN() || value.isInfinite()) error("$key is not a real number")
        if (value < -WORLD_EDGE || value > WORLD_EDGE) error("$key is outside the world, which ends at 30,000,000")
        return value
    }

    private companion object {
        const val WORLD_EDGE = 30_000_000.0
        const val CLICK = "click"
        const val NONE = "none"
        const val BACKGROUND = "background must be default, none, #RRGGBB or #AARRGGBB in quotes"
    }
}
