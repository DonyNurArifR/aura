package com.aura.core

/** The small part of Markdown that chat models write. Anything else stays as the text it was. */
sealed interface Block {
    data class Paragraph(val spans: List<Span>) : Block
    data class Heading(val spans: List<Span>) : Block
    /** [marker] is the bullet or number shown before the item. [depth] is 0 for a top level item. */
    data class Item(val marker: String, val depth: Int, val spans: List<Span>) : Block
    data class Code(val text: String) : Block
}

data class Span(val text: String, val bold: Boolean = false, val italic: Boolean = false, val code: Boolean = false)

private val HEADING = Regex("^#{1,6}\\s+(.*)$")
private val BULLET = Regex("^(\\s*)[-*+]\\s+(.*)$")
private val NUMBERED = Regex("^(\\s*)(\\d{1,3})[.)]\\s+(.*)$")
private val INLINE = Regex("`([^`]+)`|\\*\\*(.+?)\\*\\*|(?<![\\w*])\\*(?![\\s*])(.+?)(?<![\\s*])\\*(?![\\w*])")

fun parseMarkdown(text: String): List<Block> {
    val blocks = mutableListOf<Block>()
    val paragraph = mutableListOf<String>()
    var code: MutableList<String>? = null

    fun flush() {
        if (paragraph.isNotEmpty()) blocks += Block.Paragraph(spans(paragraph.joinToString("\n")))
        paragraph.clear()
    }

    for (line in text.lines()) {
        val open = code
        if (line.trimStart().startsWith("```")) {
            if (open == null) {
                flush()
                code = mutableListOf()
            } else {
                blocks += Block.Code(open.joinToString("\n"))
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
        when {
            line.isBlank() -> flush()
            heading != null -> {
                flush()
                blocks += Block.Heading(spans(heading.groupValues[1]))
            }
            bullet != null -> {
                flush()
                blocks += Block.Item("\u2022", bullet.groupValues[1].length / 2, spans(bullet.groupValues[2]))
            }
            numbered != null -> {
                flush()
                blocks += Block.Item("${numbered.groupValues[2]}.", numbered.groupValues[1].length / 2, spans(numbered.groupValues[3]))
            }
            else -> paragraph += line
        }
    }
    // A reply still streaming has an unclosed fence: show what there is as code.
    code?.let { blocks += Block.Code(it.joinToString("\n")) }
    flush()
    return blocks
}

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
