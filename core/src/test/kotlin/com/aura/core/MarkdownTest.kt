package com.aura.core

import kotlin.test.Test
import kotlin.test.assertEquals

class MarkdownTest {
    @Test fun blocksAreRecognised() {
        val blocks = parseMarkdown("## Plan\n\nFirst line\nsecond line\n- one\n  - nested\n2) two\n```kotlin\nval a = 1 * 2\n```")
        assertEquals(
            listOf(
                Block.Heading(2, listOf(Span("Plan"))),
                Block.Paragraph(listOf(Span("First line\nsecond line"))),
                Block.Item("\u2022", 0, listOf(Span("one"))),
                Block.Item("\u2022", 1, listOf(Span("nested"))),
                Block.Item("2.", 0, listOf(Span("two"))),
                Block.Code("val a = 1 * 2", "kotlin"),
            ),
            blocks,
        )
    }

    @Test fun inlineStylesAreSplit() {
        assertEquals(
            listOf(Block.Paragraph(listOf(Span("a "), Span("b", bold = true), Span(" "), Span("c", italic = true), Span(" "), Span("d*e", code = true)))),
            parseMarkdown("a **b** *c* `d*e`"),
        )
    }

    @Test fun arithmeticAndLoneMarksStayText() {
        for (text in listOf("2 * 3 * 4 = 24", "a*b*c", "** not closed", "snake_case_name")) {
            assertEquals(listOf(Block.Paragraph(listOf(Span(text)))), parseMarkdown(text), text)
        }
    }

    @Test fun anOpenFenceWhileStreamingShowsAsCode() {
        assertEquals(listOf(Block.Code("x = 1")), parseMarkdown("```\nx = 1"))
    }

    @Test fun quotesRulesAndTables() {
        val blocks = parseMarkdown("> wise\n> words\n\n---\n\n| A | B |\n|---|:-:|\n| 1 | **2** |\n| 3 | 4 |\nafter")
        assertEquals(
            listOf(
                Block.Quote(listOf(Span("wise\nwords"))),
                Block.Rule,
                Block.Table(
                    listOf(listOf(Span("A")), listOf(Span("B"))),
                    listOf(listOf(listOf(Span("1")), listOf(Span("2", bold = true))), listOf(listOf(Span("3")), listOf(Span("4")))),
                ),
                Block.Paragraph(listOf(Span("after"))),
            ),
            blocks,
        )
    }

    @Test fun aPipeInTextIsNotATable() {
        assertEquals(listOf(Block.Paragraph(listOf(Span("a | b\nc")))), parseMarkdown("a | b\nc"))
        assertEquals(listOf(Block.Item("\u2022", 0, listOf(Span("a")))), parseMarkdown("- a"))
    }
}
