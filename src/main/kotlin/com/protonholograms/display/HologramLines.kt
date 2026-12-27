package com.protonholograms.display

object HologramLines {

    fun add(lines: List<String>, text: String): List<String> = lines + text

    fun set(lines: List<String>, at: Int, text: String): List<String>? =
        if (at !in 1..lines.size) null else lines.toMutableList().also { it[at - 1] = text }

    fun insert(lines: List<String>, at: Int, text: String): List<String>? =
        if (at !in 1..lines.size + 1) null else lines.toMutableList().also { it.add(at - 1, text) }

    fun remove(lines: List<String>, at: Int): List<String>? =
        if (at !in 1..lines.size) null else lines.toMutableList().also { it.removeAt(at - 1) }

    fun move(lines: List<String>, from: Int, to: Int): List<String>? =
        if (from !in 1..lines.size || to !in 1..lines.size) null else lines.toMutableList().also { it.add(to - 1, it.removeAt(from - 1)) }
}
