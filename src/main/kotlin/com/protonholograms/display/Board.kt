package com.protonholograms.display

class Board(pages: Int = 1, seconds: Int = 0, clicks: List<Action> = emptyList()) {

    class Turning(val pages: Int, seconds: Int, val clicks: List<Action> = emptyList()) {

        private val period = seconds * 1000L

        val alone = seconds > 0 && pages > 1

        val clickable = clicks.isNotEmpty() || seconds == 0 && pages > 1

        fun pageAt(millis: Long): Int = if (alone) ((millis / period) % pages).toInt() else 0

        fun after(millis: Long): Long = if (alone) (millis / period + 1) * period else Long.MAX_VALUE
    }

    @Volatile
    var turning = Turning(pages, seconds, clicks)
}
