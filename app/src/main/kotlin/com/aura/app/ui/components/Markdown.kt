package com.aura.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.aura.core.Block
import com.aura.core.Span
import com.aura.core.parseMarkdown

private val Body = TextStyle(fontSize = 16.sp, lineHeight = 24.sp)

/** Space above a block: tight inside a list, roomy between paragraphs, extra before a heading. */
private fun gapAbove(previous: Block?, block: Block): Int = when {
    previous == null -> 0
    block is Block.Heading -> if (previous is Block.Heading) 12 else 28
    previous is Block.Heading -> 8
    previous is Block.Item && block is Block.Item -> 8
    previous is Block.Item || block is Block.Item -> 14
    else -> 18
}

/** A model reply. Links are shown as written and are never tappable. */
@Composable
fun MarkdownText(text: String, onCopyCode: (String) -> Unit, modifier: Modifier = Modifier) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    // Parsed once per text, not on every recomposition: a streaming reply recomposes for every few characters.
    val blocks = remember(text) { parseMarkdown(text) }
    SelectionContainer(modifier) {
        Column {
            var previous: Block? = null
            blocks.forEach { block ->
                Box(Modifier.padding(top = gapAbove(previous, block).dp)) {
                    when (block) {
                        is Block.Paragraph -> Text(block.spans.styled(), style = Body)
                        is Block.Heading -> Text(
                            block.spans.styled(),
                            style = when (block.level) {
                                1 -> TextStyle(fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold)
                                2 -> TextStyle(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold)
                                else -> TextStyle(fontSize = 17.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold)
                            },
                        )
                        is Block.Item -> Row(Modifier.padding(start = (block.depth.coerceAtMost(3) * 20).dp)) {
                            Text(
                                block.marker,
                                Modifier.widthIn(min = if (block.marker == "\u2022") 22.dp else 28.dp),
                                style = Body,
                                color = muted,
                            )
                            Text(block.spans.styled(), style = Body, modifier = Modifier.weight(1f))
                        }
                        is Block.Quote -> Row(Modifier.height(IntrinsicSize.Min)) {
                            Box(
                                Modifier.width(3.dp).fillMaxHeight()
                                    .background(MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(2.dp)),
                            )
                            Text(block.spans.styled(), style = Body, color = muted, modifier = Modifier.padding(start = 14.dp))
                        }
                        Block.Rule -> HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        is Block.Table -> TableBlock(block)
                        is Block.Code -> Column(
                            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp)),
                        ) {
                            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    block.language.ifBlank { "code" },
                                    Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = muted,
                                )
                                QuietButton("Copy code") { onCopyCode(block.text) }
                            }
                            Text(
                                block.text,
                                style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 20.sp),
                                softWrap = false,
                                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                            )
                        }
                    }
                }
                previous = block
            }
        }
    }
}

@Composable
private fun TableBlock(table: Block.Table) {
    val columns = table.header.size
    val all = listOf(table.header) + table.rows
    val natural = List(columns) { c ->
        val longest = all.maxOf { row -> row.getOrNull(c)?.sumOf { it.text.length } ?: 0 }
        (longest * 7 + 28).coerceIn(72, 240)
    }
    val line = MaterialTheme.colorScheme.outlineVariant
    val shape = RoundedCornerShape(10.dp)
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().border(1.dp, line, shape).clip(shape)) {
        // A table that fits fills the width; a wider one scrolls sideways inside its border.
        val available = maxWidth.value
        // Each column gets room for its longest word; what is left is shared by how much more text each one has.
        val longestWord = List(columns) { c ->
            all.maxOf { row -> row.getOrNull(c)?.joinToString("") { it.text }.orEmpty().split(' ').maxOfOrNull { it.length } ?: 0 }
        }
        val mins = longestWord.map { it * 8.5f + 26f }
        val spare = available - mins.sum()
        val want = natural.mapIndexed { c, w -> (w - mins[c]).coerceAtLeast(0f) }
        val wantTotal = want.sum()
        val widths = mins.mapIndexed { c, m ->
            val share = if (spare <= 0f) 0f else if (wantTotal > 0f) spare * want[c] / wantTotal else spare / columns
            (m + share).dp
        }
        Column(Modifier.horizontalScroll(rememberScrollState())) {
            all.forEachIndexed { r, row ->
                if (r > 0) HorizontalDivider(color = line)
                Row(if (r == 0) Modifier.background(MaterialTheme.colorScheme.surfaceVariant) else Modifier) {
                    for (c in 0 until columns) {
                        Text(
                            (row.getOrNull(c) ?: emptyList()).styled(),
                            modifier = Modifier.width(widths[c]).padding(horizontal = 12.dp, vertical = 9.dp),
                            style = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = if (r == 0) FontWeight.SemiBold else null),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun List<Span>.styled(): AnnotatedString {
    val codeBackground = MaterialTheme.colorScheme.surfaceVariant
    return buildAnnotatedString {
        forEach { span ->
            val style = SpanStyle(
                fontWeight = if (span.bold) FontWeight.SemiBold else null,
                fontStyle = if (span.italic) FontStyle.Italic else null,
                fontFamily = if (span.code) FontFamily.Monospace else null,
                fontSize = if (span.code) 0.9.em else androidx.compose.ui.unit.TextUnit.Unspecified,
                background = if (span.code) codeBackground else androidx.compose.ui.graphics.Color.Unspecified,
            )
            withStyle(style) { append(span.text) }
        }
    }
}
