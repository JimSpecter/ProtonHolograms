package com.protonholograms.display

class HologramDiff(
    val added: List<Hologram>,
    val removed: List<Hologram>,
    val renamed: List<Pair<Hologram, Hologram>>,
    val retexted: List<Pair<Hologram, Hologram>>,
    val moved: List<Pair<Hologram, Hologram>>,
    val broken: List<Hologram>,
) {

    companion object {
        fun of(current: Map<String, Hologram>, fresh: Map<String, Hologram>, unloadable: Set<String>): HologramDiff {
            val added = fresh.filterKeys { it !in current }.values.sortedBy { it.name }
            val removed = ArrayList<Hologram>()
            val renamed = ArrayList<Pair<Hologram, Hologram>>()
            val retexted = ArrayList<Pair<Hologram, Hologram>>()
            val moved = ArrayList<Pair<Hologram, Hologram>>()
            val broken = ArrayList<Hologram>()
            for ((key, now) in current.toSortedMap()) {
                val file = fresh[key]
                when {
                    file == null && key in unloadable -> broken += now
                    file == null -> removed += now
                    else -> {
                        if (file.name != now.name) renamed += now to file
                        if (file.lines != now.lines || file.style != now.style) retexted += now to file
                        val a = now.place
                        val b = file.place
                        if (a.world != b.world || a.x != b.x || a.y != b.y || a.z != b.z || a.yaw != b.yaw) moved += now to file
                    }
                }
            }
            return HologramDiff(added, removed, renamed, retexted, moved, broken)
        }
    }
}
