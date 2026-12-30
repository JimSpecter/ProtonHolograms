package com.protonholograms.display

data class Pages(val all: List<List<String>>, val seconds: Int = 0, val clicks: List<Action> = emptyList()) {

    val size get() = all.size

    fun change(page: Int, lines: List<String>): Pages = copy(all = all.toMutableList().also { it[page - 1] = lines })

    fun add(lines: List<String>): Pages = copy(all = all + listOf(lines))

    fun remove(page: Int): Pages? =
        if (page !in 1..size) null else copy(all = all.toMutableList().also { it.removeAt(page - 1) })

    fun move(from: Int, to: Int): Pages? =
        if (from !in 1..size || to !in 1..size) null else copy(all = all.toMutableList().also { it.add(to - 1, it.removeAt(from - 1)) })

    companion object {
        const val MOST_SECONDS = 86_400
        const val NEVER = -1
    }
}
