package com.protonholograms.display

class Layout(private val things: Things) {

    class Piece(val kind: Part.Kind, val look: Part.Look, val spans: List<Part.Span>)

    private enum class Thing(val kind: Part.Kind) { ITEM(Part.Kind.ITEM), BLOCK(Part.Kind.BLOCK), HEAD(Part.Kind.ITEM) }

    private class Written(val thing: Thing, val value: String)

    private class Rows(val thing: Written?, val first: Int, val lines: MutableList<String>)

    private class Laid(val row: Rows, val content: Content)

    fun refused(pages: Pages): HologramText.Refused? {
        if (pages.size == 0) return HologramText.Refused(null, HologramText.Refusal.Blank)
        pages.all.forEachIndexed { at, lines ->
            val refused = refused(lines)
            if (refused != null) return HologramText.Refused(refused.line, refused.refusal, at + 1)
        }
        return null
    }

    fun refused(lines: List<String>): HologramText.Refused? {
        val texts = ArrayList<Int>()
        lines.forEachIndexed { at, line ->
            val written = written(line)
            if (written == null) {
                texts += at
            } else if (PlaceholderText.names(line).isEmpty()) {
                try {
                    read(written, written.value)
                } catch (e: IllegalArgumentException) {
                    return HologramText.Refused(at + 1, HologramText.Refusal.Unusable(e.message.orEmpty()))
                }
            }
        }
        val shows = texts.size < lines.size
        if (texts.isEmpty() && shows) return null
        val refused = HologramText.refused(texts.map(lines::get)) ?: return null
        if (refused.refusal == HologramText.Refusal.Blank && shows) return null
        return HologramText.Refused(refused.line?.let { texts[it - 1] + 1 }, refused.refusal)
    }

    fun pieces(pages: Pages, style: Style): List<List<Piece>> {
        val all = pages.all.mapIndexed { at, lines -> laid(lines.map { it.replace(PAGE, "${at + 1}").replace(PAGES, "${pages.size}") }) }
        val tallest = all.maxOf(::height)
        return all.map { pieces(it, style, tallest - height(it)) }
    }

    fun pieces(lines: List<String>, style: Style): List<Piece> = pieces(laid(lines), style, 0f)

    private fun laid(lines: List<String>): List<Laid> {
        val rows = ArrayList<Rows>()
        lines.forEachIndexed { at, line ->
            val written = written(line)
            val last = rows.lastOrNull()
            if (written == null && last != null && last.thing == null) last.lines += line else rows += Rows(written, at + 1, mutableListOf(line))
        }
        return rows.map { Laid(it, content(it)) }
    }

    private fun height(page: List<Laid>): Float = page.fold(0f) { height, laid -> height + laid.content.height }

    private fun pieces(page: List<Laid>, style: Style, from: Float): List<Piece> {
        var base = from
        return page.asReversed().map { laid ->
            val row = laid.row
            val template = row.lines.takeIf { row.thing?.thing == Thing.HEAD || PlaceholderText.names(it).isNotEmpty() }
            val look = Part.Look(laid.content, style, base, template)
            val spans = spans(row, base, laid.content.height)
            base += laid.content.height
            Piece(row.thing?.thing?.kind ?: Part.Kind.TEXT, look, spans)
        }.asReversed()
    }

    fun filled(look: Part.Look, values: List<String>): Part.Look {
        val template = look.template ?: return look
        val written = written(template[0]) ?: return look.copy(content = Content.Text(PlaceholderText.fill(template, values)))
        return try {
            look.copy(content = read(written, PlaceholderText.insert(written.value, values)))
        } catch (e: IllegalArgumentException) {
            look
        }
    }

    private fun spans(row: Rows, base: Float, height: Float): List<Part.Span> {
        if (row.thing != null) return listOf(Part.Span(row.first, base, base + height))
        var top = base + height
        return row.lines.mapIndexed { at, line ->
            val from = top - Content.Text(HologramText.parse(line)).height
            Part.Span(row.first + at, from, top).also { top = from }
        }
    }

    private fun content(row: Rows): Content {
        val written = row.thing ?: return Content.Text(HologramText.parse(row.lines))
        if (PlaceholderText.names(written.value).isEmpty()) return read(written, written.value)
        return if (written.thing == Thing.BLOCK) things.noBlock else things.noItem
    }

    private fun read(written: Written, value: String): Content = when (written.thing) {
        Thing.ITEM -> things.item(value)
        Thing.BLOCK -> things.block(value)
        Thing.HEAD -> things.head(value)
    }

    private fun written(line: String): Written? {
        val match = pattern.matchEntire(line) ?: return null
        return Written(Thing.valueOf(match.groupValues[1].uppercase()), match.groupValues[2].trim())
    }

    private companion object {
        const val PAGE = "{page}"
        const val PAGES = "{pages}"
        val pattern = Regex("\\s*<(item|block|head):(.+)>\\s*", RegexOption.IGNORE_CASE)
    }
}
