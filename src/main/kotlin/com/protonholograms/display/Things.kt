package com.protonholograms.display

interface Things {

    val noItem: Content

    val noBlock: Content

    fun item(written: String): Content

    fun block(written: String): Content

    fun head(owner: String): Content
}
