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

    fun save(hologram: Hologram, lines: List<String> = hologram.lines, place: Part.Place = hologram.place, style: Style = hologram.style) {
        folder.mkdirs()
        val data = linkedMapOf<String, Any>(
            "world" to place.world,
            "x" to place.x,
            "y" to place.y,
            "z" to place.z,
            "yaw" to place.yaw.toDouble(),
            "lines" to lines,
            "facing" to style.facing.word,
            "background" to Style.backgroundWord(style.background),
            "shadow" to style.shadow,
            "size" to style.size.toDouble(),
        )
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
        val lines = lines(data)
        val refused = layout.refused(lines)
        if (refused != null) {
            val part = if (refused.line == null || lines.size == 1) "its text" else "its line ${refused.line}"
            when (val refusal = refused.refusal) {
                is HologramText.Refusal.Unsupported -> error("$part uses ${HologramText.describe(refusal.tags)}, which holograms cannot use")
                is HologramText.Refusal.TooLong -> error("one part of $part is ${refusal.bytes} bytes and the game allows ${HologramText.MAX_PART_BYTES}")
                is HologramText.Refusal.Unreadable -> error("$part cannot be read, ${refusal.reason}")
                is HologramText.Refusal.Unusable -> error("$part cannot be used, ${refusal.reason}")
                HologramText.Refusal.TooDeep -> error("$part has more than ${HologramText.MAX_DEPTH} tags inside each other, which can disconnect players")
                HologramText.Refusal.TooBig -> error("its text is more than the game can receive at once")
                HologramText.Refusal.Blank -> error("its text is empty")
            }
        }
        return Hologram(
            file.name.removeSuffix(".yml"),
            data["world"] as? String ?: error("world is missing"),
            number(data, "x"),
            number(data, "y"),
            number(data, "z"),
            lines,
            style(data),
            yaw(data),
        )
    }

    private fun lines(data: Map<String, Any?>): List<String> {
        if (data.containsKey("text") && data.containsKey("lines")) error("it has both text and lines, so keep only lines")
        val written = when (val value = data["lines"] ?: data["text"] ?: error("lines are missing")) {
            is String -> listOf(value.trimEnd('\n'))
            is List<*> -> value.mapIndexed { at, line ->
                when (line) {
                    null -> ""
                    is String -> line.trimEnd('\n')
                    else -> error("line ${at + 1} is not text, so put it in quotes")
                }
            }
            else -> error("lines is not a list of text")
        }
        if (written.isEmpty()) error("it has no lines")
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
        return Style(facing, background, shadow, size)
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
        const val BACKGROUND = "background must be default, none, #RRGGBB or #AARRGGBB in quotes"
    }
}
