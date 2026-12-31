package com.protonholograms.imports

import com.protonholograms.display.Hologram
import com.protonholograms.display.HologramNames
import java.io.File

class Imports(private val plugins: File, things: OldThings) {

    class Found(val counts: Map<String, Int>, val notes: List<String>)

    class Result(val holograms: List<Hologram>, val notes: List<String>)

    private val sources = listOf(DecentHolograms(things), FancyHolograms(things), HolographicDisplays(things))

    val names: List<String> = sources.map { it.name }

    fun found(): Found {
        val counts = LinkedHashMap<String, Int>()
        val notes = ArrayList<String>()
        for (source in sources) {
            val folder = File(plugins, source.name)
            try {
                source.missed(folder)?.let(notes::add)
                source.holograms(folder).size.takeIf { it > 0 }?.let { counts[source.name] = it }
            } catch (e: Exception) {
                notes += "The holograms of ${source.name} cannot be read, because ${reason(e)}."
            }
        }
        return Found(counts, notes)
    }

    fun read(name: String): Result {
        val source = sources.first { it.name == name }
        val all = source.holograms(File(plugins, name))
        val names = namesFor(all.map { it.name })
        val holograms = ArrayList<Hologram>()
        val notes = ArrayList<String>()
        all.forEachIndexed { at, old ->
            val left = LinkedHashSet<String>()
            try {
                holograms += old.convert(names[at], left)
            } catch (e: Exception) {
                notes += "${old.name} did not come over, because ${reason(e)}."
                return@forEachIndexed
            }
            if (names[at] != old.name) notes += "${old.name} is now named ${names[at]}."
            if (left.isNotEmpty()) notes += "${old.name} came over, but ${listed(left.toList())}."
        }
        return Result(holograms, notes)
    }

    private fun namesFor(old: List<String>): List<String> {
        val used = HashSet<String>()
        val kept = old.map { name -> name.takeIf { HologramNames.valid(it) && !HologramNames.reserved(it) && used.add(it.lowercase()) } }
        return old.mapIndexed { at, name ->
            kept[at] ?: run {
                val plain = name.replace(notAllowed, "_").take(LONGEST)
                val allowed = if (HologramNames.valid(plain) && !HologramNames.reserved(plain)) plain else "imported_$plain".take(LONGEST)
                generateSequence(1) { it + 1 }
                    .map { if (it == 1) allowed else "_$it".let { end -> allowed.take(LONGEST - end.length) + end } }
                    .first { used.add(it.lowercase()) }
            }
        }
    }

    private fun listed(parts: List<String>): String =
        if (parts.size == 1) parts[0] else parts.dropLast(1).joinToString(", ") + " and " + parts.last()

    private fun reason(e: Exception): String = e.message?.lineSequence()?.first()?.trimEnd('.') ?: e.javaClass.simpleName

    private companion object {
        const val LONGEST = 32
        val notAllowed = Regex("[^A-Za-z0-9_-]")
    }
}
