package com.protonholograms

import io.fairyproject.log.Log

object Console {

    fun info(text: String) = Log.info("%s", text)

    fun error(text: String) = Log.error("%s", text)
}
