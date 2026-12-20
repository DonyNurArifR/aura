package com.aura.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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

/** A model reply. Links are shown as written and are never tappable. */
@Composable
fun MarkdownText(text: String, onCopyCode: (String) -> Unit, modifier: Modifier = Modifier) {
    SelectionContainer(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            parseMarkdown(text).forEach { block ->
                when (block) {
                    is Block.Paragraph -> Text(block.spans.styled(), style = MaterialTheme.typography.bodyLarge)
                    is Block.Heading -> Text(block.spans.styled(), style = MaterialTheme.typography.titleMedium)
                    is Block.Item -> Row(Modifier.padding(start = (block.depth.coerceAtMost(3) * 20).dp)) {
                        Text(block.marker, Modifier.widthIn(min = 24.dp), style = MaterialTheme.typography.bodyLarge)
                        Text(block.spans.styled(), style = MaterialTheme.typography.bodyLarge)
                    }
                    is Block.Code -> Column(
                        Modifier.fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp),
                    ) {
                        QuietButton("Copy code", Modifier.align(Alignment.End)) { onCopyCode(block.text) }
                        Text(
                            block.text,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            softWrap = false,
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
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
                background = if (span.code) codeBackground else androidx.compose.ui.graphics.Color.Unspecified,
            )
            withStyle(style) { append(span.text) }
        }
    }
}
