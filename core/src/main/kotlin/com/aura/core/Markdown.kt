package com.aura.core

/** The small part of Markdown that chat models write. Anything else stays as the text it was. */
sealed interface Block {
    data class Paragraph(val spans: List<Span>) : Block
    /** [level] is 1 for `#` up to 6. */
    data class Heading(val level: Int, val spans: List<Span>) : Block
    /** A `>` quote; consecutive lines are one block. */
    data class Quote(val spans: List<Span>) : Block
    /** A line of `---`. */
    data object Rule : Block
    /** A pipe table: one header row and the body rows, each a list of cells. */
    data class Table(val header: List<List<Span>>, val rows: List<List<List<Span>>>) : Block
    /** [marker] is the bullet or number shown before the item. [depth] is 0 for a top level item. */
    data class Item(val marker: String, val depth: Int, val spans: List<Span>) : Block
    /** [language] is whatever followed the opening fence, or empty. */
    data class Code(val text: String, val language: String = "") : Block
}

data class Span(val text: String, val bold: Boolean = false, val italic: Boolean = false, val code: Boolean = false)

private val HEADING = Regex("^(#{1,6})\\s+(.*)$")
private val RULE = Regex("^\\s*([-*_])(\\s*\\1){2,}\\s*$")
private val QUOTE = Regex("^\\s*>\\s?(.*)$")
private val TABLE_SEPARATOR = Regex("^\\s*\\|?\\s*:?-+:?\\s*(\\|\\s*:?-+:?\\s*)*\\|?\\s*$")
private val BULLET = Regex("^(\\s*)[-*+]\\s+(.*)$")
private val NUMBERED = Regex("^(\\s*)(\\d{1,3})[.)]\\s+(.*)$")
private val INLINE = Regex("`([^`]+)`|\\*\\*(.+?)\\*\\*|(?<![\\w*])\\*(?![\\s*])(.+?)(?<![\\s*])\\*(?![\\w*])")

fun parseMarkdown(text: String): List<Block> {
    val blocks = mutableListOf<Block>()
    val paragraph = mutableListOf<String>()
    val quote = mutableListOf<String>()
    var code: MutableList<String>? = null
    var language = ""

    fun flush() {
        if (paragraph.isNotEmpty()) blocks += Block.Paragraph(spans(paragraph.joinToString("\n")))
        paragraph.clear()
        if (quote.isNotEmpty()) blocks += Block.Quote(spans(quote.joinToString("\n")))
        quote.clear()
    }

    val lines = text.lines()
    var i = 0
    while (i < lines.size) {
        val line = lines[i++]
        val open = code
        if (line.trimStart().startsWith("```")) {
            if (open == null) {
                flush()
                code = mutableListOf()
                language = line.trim().removePrefix("```").trim().takeWhile { !it.isWhitespace() }
            } else {
                blocks += Block.Code(open.joinToString("\n"), language)
                code = null
            }
            continue
        }
        if (open != null) {
            open += line
            continue
        }
        val heading = HEADING.find(line)
        val bullet = BULLET.find(line)
        val numbered = NUMBERED.find(line)
        val quoted = QUOTE.find(line)
        when {
            line.isBlank() -> flush()
            RULE.matches(line) -> {
                flush()
                blocks += Block.Rule
            }
            heading != null -> {
                flush()
                blocks += Block.Heading(heading.groupValues[1].length, spans(heading.groupValues[2]))
            }
            quoted != null -> {
                if (paragraph.isNotEmpty()) flush()
                quote += quoted.groupValues[1]
            }
            line.contains('|') && i < lines.size && lines[i].contains('-') && TABLE_SEPARATOR.matches(lines[i]) -> {
                flush()
                val header = cells(line).map(::spans)
                i++
                val rows = mutableListOf<List<List<Span>>>()
                while (i < lines.size && lines[i].isNotBlank() && lines[i].contains('|')) rows += cells(lines[i++]).map(::spans)
                blocks += Block.Table(header, rows)
            }
            bullet != null -> {
                flush()
                blocks += Block.Item("\u2022", bullet.groupValues[1].length / 2, spans(bullet.groupValues[2]))
            }
            numbered != null -> {
                flush()
                blocks += Block.Item("${numbered.groupValues[2]}.", numbered.groupValues[1].length / 2, spans(numbered.groupValues[3]))
            }
            else -> {
                if (quote.isNotEmpty()) flush()
                paragraph += line
            }
        }
    }
    // A reply still streaming has an unclosed fence: show what there is as code.
    code?.let { blocks += Block.Code(it.joinToString("\n"), language) }
    flush()
    return blocks
}

private fun cells(line: String): List<String> = line.trim().removePrefix("|").removeSuffix("|").split('|').map { it.trim() }

private fun spans(text: String): List<Span> {
    val spans = mutableListOf<Span>()
    var from = 0
    for (match in INLINE.findAll(text)) {
        if (match.range.first > from) spans += Span(text.substring(from, match.range.first))
        val (code, bold, italic) = match.destructured
        spans += when {
            code.isNotEmpty() -> Span(code, code = true)
            bold.isNotEmpty() -> Span(bold, bold = true)
            else -> Span(italic, italic = true)
        }
        from = match.range.last + 1
    }
    if (from < text.length) spans += Span(text.substring(from))
    return spans
}
