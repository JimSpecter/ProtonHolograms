package com.protonholograms.display

import java.util.Locale

object HologramNames {

    private val PATTERN = Regex("[A-Za-z0-9_-]{1,32}")
    private val RESERVED = setOf("CON", "PRN", "AUX", "NUL") + (0..9).flatMap { listOf("COM$it", "LPT$it") }

    fun valid(name: String): Boolean = PATTERN.matches(name)

    fun reserved(name: String): Boolean = name.uppercase(Locale.ROOT) in RESERVED
}
