package com.protonholograms.display

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor

class HologramStore(
    private val files: HologramFiles,
    private val layout: Layout,
    private val grid: Grid,
    private val lane: Executor,
    private val report: (String) -> Unit,
) {

    enum class Created { PLACED, NOT_SAVED, NAME_TAKEN, FILE_IN_THE_WAY, BAD_NAME, RESERVED_NAME, BAD_TEXT }

    enum class Deleted { DELETED, NOT_FOUND, NOT_DELETED }

    sealed interface Relined {
        class Changed(val count: Int) : Relined
        object Unchanged : Relined
        object NotFound : Relined
        object NotSaved : Relined
        class NoSuchLine(val lines: Int) : Relined
        class NoSuchPage(val pages: Int) : Relined
        class BadText(val refusal: HologramText.Refusal) : Relined
    }

    enum class Moved { MOVED, NOT_FOUND, NOT_SAVED }

    enum class Restyled { CHANGED, UNCHANGED, NOT_FOUND, NOT_SAVED }

    class Reloaded(
        val read: Boolean,
        val added: Int,
        val removed: Int,
        val retexted: Int,
        val moved: Int,
        val renamed: List<String>,
        val broken: List<String>,
    )

    private val holograms = ConcurrentHashMap<String, Hologram>()

    fun load() {
        val found = files.loadAll()
        when (found.problem) {
            HologramFiles.FolderProblem.NOT_A_FOLDER -> report("ProtonHolograms found a file named holograms where its holograms folder should be, so no holograms were loaded. Move that file away and restart.")
            HologramFiles.FolderProblem.UNREADABLE -> report("ProtonHolograms could not read its holograms folder, so no holograms were loaded. Check that the server can read it.")
            null -> Unit
        }
        found.unloadable.forEach { report(hidden(it)) }
        found.holograms.forEach {
            holograms[it.name.lowercase()] = it
            show(it)
        }
    }

    fun create(name: String, world: String, x: Double, y: Double, z: Double, yaw: Float, text: String, done: (Created) -> Unit) {
        if (!HologramNames.valid(name)) return done(Created.BAD_NAME)
        if (HologramNames.reserved(name)) return done(Created.RESERVED_NAME)
        if (layout.refused(listOf(text)) != null) return done(Created.BAD_TEXT)
        job {
            val key = name.lowercase()
            if (holograms.containsKey(key)) return@job done(Created.NAME_TAKEN)
            val inTheWay = files.existing(name)
            if (inTheWay != null) {
                report("ProtonHolograms did not create the hologram $name, because holograms/$inTheWay is already in the folder but not loaded. Reload to load it, or fix or remove it if it is broken.")
                return@job done(Created.FILE_IN_THE_WAY)
            }
            val hologram = Hologram(name, world, x, y, z, Pages(listOf(listOf(text))), Style(), yaw)
            try {
                files.save(hologram)
            } catch (e: Exception) {
                report("ProtonHolograms could not save the hologram $name because ${e.message}.")
                return@job done(Created.NOT_SAVED)
            }
            holograms[key] = hologram
            show(hologram)
            done(Created.PLACED)
        }
    }

    fun delete(name: String, done: (Deleted) -> Unit) {
        job {
            val hologram = holograms[name.lowercase()] ?: return@job done(Deleted.NOT_FOUND)
            try {
                files.delete(hologram)
            } catch (e: Exception) {
                report("ProtonHolograms could not delete the hologram ${hologram.name} because ${e.message}.")
                return@job done(Deleted.NOT_DELETED)
            }
            holograms.remove(name.lowercase(), hologram)
            grid.change(hologram.world, emptyList(), hologram.parts)
            done(Deleted.DELETED)
        }
    }

    fun reline(name: String, page: Int, change: (List<String>) -> List<String>?, done: (Relined) -> Unit) {
        job {
            val pages = holograms[name.lowercase()]?.pages ?: return@job done(Relined.NotFound)
            val now = pages.all.getOrNull(page - 1) ?: return@job done(Relined.NoSuchPage(pages.size))
            val lines = change(now) ?: return@job done(Relined.NoSuchLine(now.size))
            repage(name, pages.change(page, lines), lines.size, done)
        }
    }

    fun repage(name: String, change: (Pages) -> Pages?, done: (Relined) -> Unit) {
        job {
            val now = holograms[name.lowercase()]?.pages ?: return@job done(Relined.NotFound)
            val pages = change(now) ?: return@job done(Relined.NoSuchPage(now.size))
            repage(name, pages, pages.size, done)
        }
    }

    private fun repage(name: String, pages: Pages, count: Int, done: (Relined) -> Unit) {
        val hologram = holograms.getValue(name.lowercase())
        if (pages == hologram.pages) return done(Relined.Unchanged)
        layout.refused(pages)?.let { return done(Relined.BadText(it.refusal)) }
        try {
            files.save(hologram, pages)
        } catch (e: Exception) {
            report("ProtonHolograms could not save the new text of the hologram ${hologram.name} because ${e.message}. It keeps its old text.")
            return done(Relined.NotSaved)
        }
        hologram.pages = pages
        show(hologram)
        done(Relined.Changed(count))
    }

    fun pages(name: String): Pages? = holograms[name.lowercase()]?.pages

    fun move(name: String, world: String, x: Double, y: Double, z: Double, done: (Moved) -> Unit) {
        job {
            val hologram = holograms[name.lowercase()] ?: return@job done(Moved.NOT_FOUND)
            val place = Part.Place(world, x, y, z, hologram.place.yaw)
            try {
                files.save(hologram, hologram.pages, place)
            } catch (e: Exception) {
                report("ProtonHolograms could not save the new place of the hologram ${hologram.name} because ${e.message}. It stays where it was.")
                return@job done(Moved.NOT_SAVED)
            }
            hologram.place = place
            grid.move(hologram.parts, place)
            done(Moved.MOVED)
        }
    }

    fun restyle(name: String, yaw: Float?, change: (Style) -> Style, done: (Restyled) -> Unit) {
        job {
            val hologram = holograms[name.lowercase()] ?: return@job done(Restyled.NOT_FOUND)
            val style = change(hologram.style)
            val now = hologram.place
            val place = if (yaw != null && yaw != now.yaw) Part.Place(now.world, now.x, now.y, now.z, yaw) else now
            if (style == hologram.style && place === now) return@job done(Restyled.UNCHANGED)
            try {
                files.save(hologram, hologram.pages, place, style)
            } catch (e: Exception) {
                report("ProtonHolograms could not save the new look of the hologram ${hologram.name} because ${e.message}. It keeps its old look.")
                return@job done(Restyled.NOT_SAVED)
            }
            if (style != hologram.style) {
                hologram.style = style
                show(hologram)
            }
            if (place !== now) {
                hologram.place = place
                grid.move(hologram.parts, place)
            }
            done(Restyled.CHANGED)
        }
    }

    fun reload(done: (Reloaded) -> Unit) {
        job {
            val found = files.loadAll()
            when (found.problem) {
                HologramFiles.FolderProblem.NOT_A_FOLDER -> {
                    report("ProtonHolograms found a file named holograms where its holograms folder should be, so the reload changed nothing. Move that file away and reload again.")
                    return@job done(Reloaded(false, 0, 0, 0, 0, emptyList(), emptyList()))
                }
                HologramFiles.FolderProblem.UNREADABLE -> {
                    report("ProtonHolograms could not read its holograms folder, so the reload changed nothing. Check that the server can read it and reload again.")
                    return@job done(Reloaded(false, 0, 0, 0, 0, emptyList(), emptyList()))
                }
                null -> Unit
            }
            for (file in found.unloadable) {
                report(if (holograms.containsKey(file.name.lowercase())) kept(file) else hidden(file))
            }
            val fresh = found.holograms.associateBy { it.name.lowercase() }
            val diff = HologramDiff.of(HashMap(holograms), fresh, found.unloadable.map { it.name.lowercase() }.toSet())
            for (hologram in diff.removed) {
                holograms.remove(hologram.name.lowercase(), hologram)
                grid.change(hologram.world, emptyList(), hologram.parts)
            }
            for ((hologram, file) in diff.renamed) hologram.name = file.name
            for ((hologram, file) in diff.retexted) {
                hologram.pages = file.pages
                hologram.style = file.style
                show(hologram)
            }
            for ((hologram, file) in diff.moved) {
                hologram.place = file.place
                grid.move(hologram.parts, file.place)
            }
            for (hologram in diff.added) {
                holograms[hologram.name.lowercase()] = hologram
                show(hologram)
            }
            done(Reloaded(true, diff.added.size, diff.removed.size, diff.retexted.size, diff.moved.size, diff.renamed.map { it.second.name }, diff.broken.map { it.name }))
        }
    }

    fun bring(read: () -> List<Hologram>, done: (Int, List<String>) -> Unit) {
        job {
            var added = 0
            val notes = ArrayList<String>()
            for (hologram in read()) {
                val name = hologram.name
                val refused = layout.refused(hologram.pages)
                val problem = when {
                    holograms.containsKey(name.lowercase()) || files.existing(name) != null -> "there already is one with that name"
                    refused != null -> "its text cannot be used here, on line ${refused.line ?: 1} of page ${refused.page}"
                    else -> null
                }
                if (problem != null) {
                    notes += "$name was left out, because $problem."
                    continue
                }
                try {
                    files.save(hologram)
                } catch (e: Exception) {
                    notes += "$name could not be saved, because ${e.message}."
                    continue
                }
                holograms[name.lowercase()] = hologram
                show(hologram)
                added++
            }
            done(added, notes)
        }
    }

    fun names(): List<String> = holograms.values.map { it.name }.sortedWith(String.CASE_INSENSITIVE_ORDER)

    private fun show(hologram: Hologram) {
        val left = hologram.parts.toMutableList()
        val added = ArrayList<Part>()
        val pages = hologram.pages
        hologram.board.turning = Board.Turning(pages.size, pages.seconds, pages.clicks)
        hologram.parts = pages.all.indices.flatMap { page ->
            layout.pieces(pages, page, hologram.style).map { piece ->
                val kept = left.firstOrNull { it.page == page && it.kind == piece.kind }
                if (kept == null) {
                    Part(piece.kind, piece.look, hologram.place, board = hologram.board, page = page, spans = piece.spans).also(added::add)
                } else {
                    left.remove(kept)
                    if (kept.look != piece.look) kept.look = piece.look
                    kept.spans = piece.spans
                    kept
                }
            }
        }
        grid.farthest = maxOf(grid.farthest, hologram.style.distance ?: 0)
        grid.change(hologram.world, added, left)
    }

    private fun job(work: () -> Unit) = lane.execute {
        try {
            work()
        } catch (e: Exception) {
            report("ProtonHolograms hit an error while working on its hologram files: $e")
        }
    }

    private fun hidden(file: HologramFiles.Unloadable) =
        "ProtonHolograms could not load holograms/${file.fileName} because ${file.reason}. That hologram stays hidden until the file is fixed."

    private fun kept(file: HologramFiles.Unloadable) =
        "ProtonHolograms could not load holograms/${file.fileName} because ${file.reason}. That hologram keeps showing its last good version until the file is fixed."
}
