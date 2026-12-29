package com.protonholograms.display

data class Style(
    val facing: Facing = Facing.CENTER,
    val background: Int? = null,
    val shadow: Boolean = false,
    val size: Float = 1f,
    val distance: Int? = null,
    val permission: String? = null,
) {

    enum class Facing(val id: Byte, val word: String) {
        FIXED(0, "fixed"),
        VERTICAL(1, "vertical"),
        HORIZONTAL(2, "horizontal"),
        CENTER(3, "center"),
        ;

        companion object {
            fun of(word: String): Facing? = entries.firstOrNull { it.word.equals(word, ignoreCase = true) }
        }
    }

    val flags: Byte get() = if (shadow) SHADOW else 0

    companion object {
        const val MIN_SIZE = 0.1f
        const val MAX_SIZE = 10f
        const val MIN_DISTANCE = 4
        const val MAX_DISTANCE = 128
        const val DEFAULT_BACKGROUND = 0x40000000
        private const val SHADOW: Byte = 1

        fun background(word: String): Result<Int?> {
            val value = word.trim()
            return when {
                value.equals("default", ignoreCase = true) -> Result.success(null)
                value.equals("none", ignoreCase = true) -> Result.success(0)
                Regex("#[0-9a-fA-F]{6}").matches(value) -> Result.success((0xFF000000 or value.substring(1).toLong(16)).toInt())
                Regex("#[0-9a-fA-F]{8}").matches(value) -> Result.success(value.substring(1).toLong(16).toInt())
                else -> Result.failure(IllegalArgumentException("a background is default, none, #RRGGBB or #AARRGGBB"))
            }
        }

        fun backgroundWord(background: Int?): String = when (background) {
            null -> "default"
            0 -> "none"
            else -> "#" + String.format("%08X", background)
        }

        fun permission(word: String): String? = word.takeIf { Regex("[A-Za-z0-9_.*-]{1,100}").matches(it) }

        fun size(value: Double): Float? = value.toFloat().takeIf { !value.isNaN() && it in MIN_SIZE..MAX_SIZE }
    }
}
