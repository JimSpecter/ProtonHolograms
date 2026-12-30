package com.protonholograms.display

import net.kyori.adventure.text.minimessage.MiniMessage

data class Action(val kind: Kind, val what: String, val page: Int? = null, val line: Int? = null, val side: Side? = null, val needs: List<String> = emptyList()) {

    enum class Kind { COMMAND, CONSOLE, MESSAGE, TELEPORT, SERVER, SOUND, PAGE }

    enum class Side { LEFT, RIGHT }

    val key: String get() = (listOfNotNull(page?.let { "page $it" }, line?.let { "line $it" }, side?.name) + needs.map { "permission $it" } + kind.name).joinToString(" ").lowercase()

    fun fits(page: Int, line: Int?, side: Side): Boolean =
        (this.page == null || this.page == page) && (this.line == null || this.line == line) && (this.side == null || this.side == side)

    companion object {
        const val NEXT = "next"
        const val BACK = "back"
        private val sound = Regex("[a-z0-9_.:/-]+( [0-9.]+){0,2}")
        private val server = Regex("[A-Za-z0-9_.-]+")

        fun of(written: String): Action {
            var rest = written.trim()
            fun word(): String {
                val word = rest.substringBefore(' ')
                rest = rest.substringAfter(' ', "").trimStart()
                return word.lowercase()
            }
            var page: Int? = null
            var line: Int? = null
            var side: Side? = null
            val needs = ArrayList<String>()
            while (rest.isNotEmpty()) {
                when (val word = word()) {
                    "left" -> side = Side.LEFT
                    "right" -> side = Side.RIGHT
                    "line" -> line = number(word(), "line")
                    "permission" -> needs += Style.permission(word()) ?: throw IllegalArgumentException("permission needs a name like shop.vip after it")
                    "page" -> if (' ' in rest) page = number(word(), "page") else return checked(Action(Kind.PAGE, rest.lowercase(), page, line, side, needs))
                    else -> {
                        val kind = Kind.entries.firstOrNull { it.name.equals(word, ignoreCase = true) } ?: throw IllegalArgumentException("a click cannot do \"$word\"")
                        return checked(Action(kind, rest, page, line, side, needs))
                    }
                }
            }
            throw IllegalArgumentException("it does not say what the click does")
        }

        private fun checked(action: Action): Action {
            val what = action.what
            if (what.isEmpty()) throw IllegalArgumentException("there is nothing after ${action.kind.name.lowercase()}")
            when (action.kind) {
                Kind.COMMAND, Kind.CONSOLE -> return action.copy(what = what.removePrefix("/"))
                Kind.MESSAGE -> try {
                    MiniMessage.miniMessage().deserialize(what)
                } catch (e: RuntimeException) {
                    throw IllegalArgumentException("the message cannot be read")
                }
                Kind.TELEPORT -> Spot.of(what)
                Kind.SERVER -> require(server.matches(what)) { "$what is not a server name" }
                Kind.SOUND -> require(sound.matches(what)) { "$what is not a sound name" }
                Kind.PAGE -> if (what != NEXT && what != BACK) number(what, "page")
            }
            return action
        }

        private fun number(word: String, what: String): Int =
            word.toIntOrNull()?.takeIf { it > 0 } ?: throw IllegalArgumentException("$what needs a number from 1 up after it")
    }

    class Spot(val world: String, val x: Double, val y: Double, val z: Double, val yaw: Float?, val pitch: Float?) {

        companion object {
            fun of(written: String): Spot {
                val words = written.split(' ')
                val numbers = words.drop(1).map { it.toDoubleOrNull()?.takeIf(Double::isFinite) }
                if (numbers.size != 3 && numbers.size != 5 || null in numbers) throw IllegalArgumentException("teleport is a world, x, y and z, and maybe yaw and pitch")
                return Spot(words[0], numbers[0]!!, numbers[1]!!, numbers[2]!!, numbers.getOrNull(3)?.toFloat(), numbers.getOrNull(4)?.toFloat())
            }
        }
    }
}
