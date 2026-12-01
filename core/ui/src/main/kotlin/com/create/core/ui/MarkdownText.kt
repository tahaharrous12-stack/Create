package com.create.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private sealed class Segment {

    data class Text(val content: String) : Segment()

    data class Code(val language: String?, val content: String) : Segment()
}

private fun parseSegments(markdown: String): List<Segment> {
    val segments = mutableListOf<Segment>()
    val textBuffer = StringBuilder()
    val codeBuffer = StringBuilder()
    var inCode = false
    var language: String? = null

    markdown.lines().forEach { line ->
        val isFence = line.trimStart().startsWith("```")
        when {
            isFence && !inCode -> {
                if (textBuffer.isNotBlank()) {
                    segments += Segment.Text(textBuffer.toString().trimEnd())
                    textBuffer.setLength(0)
                }
                inCode = true
                language = line.trimStart().removePrefix("```").trim().ifEmpty { null }
            }
            isFence && inCode -> {
                segments += Segment.Code(language, codeBuffer.toString().trimEnd('\n'))
                codeBuffer.setLength(0)
                inCode = false
            }
            inCode -> codeBuffer.appendLine(line)
            else -> textBuffer.appendLine(line)
        }
    }
    if (inCode && codeBuffer.isNotEmpty()) {
        segments += Segment.Code(language, codeBuffer.toString().trimEnd('\n'))
    }
    if (textBuffer.isNotBlank()) {
        segments += Segment.Text(textBuffer.toString().trimEnd())
    }
    return segments
}

private val inlineRegex = Regex("\\*\\*(.+?)\\*\\*|`([^`]+)`")

/** Negrita **x** y código inline `x`. Suficiente para respuestas de código. */
fun inlineMarkdown(text: String): AnnotatedString = buildAnnotatedString {
    var index = 0
    for (match in inlineRegex.findAll(text)) {
        append(text.substring(index, match.range.first))
        val bold = match.groupValues[1]
        val code = match.groupValues[2]
        if (bold.isNotEmpty()) {
            pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
            append(bold)
            pop()
        } else {
            pushStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = Color(0x1A808080)))
            append(code)
            pop()
        }
        index = match.range.last + 1
    }
    append(text.substring(index))
}

/**
 * Markdown ligero para streaming: encabezados, listas, citas, negrita,
 * código inline y bloques de código cercados copiables.
 */
@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        parseSegments(markdown).forEach { segment ->
            when (segment) {
                is Segment.Code -> CodeBlock(language = segment.language, code = segment.content)
                is Segment.Text -> MarkdownBlockText(segment.content)
            }
        }
    }
}

@Composable
private fun MarkdownBlockText(content: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        content.lines().forEach { rawLine ->
            val line = rawLine.trim()
            when {
                line.isEmpty() -> Spacer(modifier = Modifier.height(4.dp))

                line.startsWith("#") -> {
                    val level = line.takeWhile { it == '#' }.length
                    val text = line.dropWhile { it == '#' }.trim()
                    Text(
                        text = inlineMarkdown(text),
                        style = when (level) {
                            1 -> MaterialTheme.typography.titleLarge
                            2 -> MaterialTheme.typography.titleMedium
                            else -> MaterialTheme.typography.titleSmall
                        },
                    )
                }

                line.startsWith("- ") || line.startsWith("* ") -> Row {
                    Text(text = "•  ", style = MaterialTheme.typography.bodyLarge)
                    Text(text = inlineMarkdown(line.drop(2)), style = MaterialTheme.typography.bodyLarge)
                }

                Regex("^\\d+\\.\\s").containsMatchIn(line) ->
                    Text(text = inlineMarkdown(line), style = MaterialTheme.typography.bodyLarge)

                line.startsWith(">") -> Text(
                    text = inlineMarkdown(line.drop(1).trim()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp),
                )

                else -> Text(text = inlineMarkdown(line), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
