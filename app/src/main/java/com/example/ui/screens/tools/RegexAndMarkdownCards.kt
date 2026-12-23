package com.example.ui.screens.tools

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.MarkdownBlock
import com.example.core.ProToolsUtils
import com.example.ui.components.PrecisionCard
import com.example.ui.screens.copyToClipboard
import com.example.ui.theme.SignalGreen
import com.example.ui.viewmodel.ToolsLabUiState
import com.example.ui.viewmodel.ToolsLabViewModel

@Composable
fun RegexAndMarkdownCards(
    labState: ToolsLabUiState,
    labViewModel: ToolsLabViewModel
) {
    val context = LocalContext.current
    var showMarkdownPreview by remember { mutableStateOf(true) }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Regex Tester
        PrecisionCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.FindReplace,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Regex Tester",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Live match highlighting, capture groups & presets",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "${labState.regexResult.matches.size} hit(s)",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (labState.regexResult.error != null) {
                            MaterialTheme.colorScheme.error
                        } else if (labState.regexResult.matches.isNotEmpty()) {
                            SignalGreen
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        fontWeight = FontWeight.Bold
                    )
                }

                // Preset chips
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ProToolsUtils.regexPresets) { preset ->
                        FilterChip(
                            selected = labState.regexPattern == preset.pattern,
                            onClick = { labViewModel.applyRegexPreset(preset) },
                            label = { Text(preset.label) },
                            modifier = Modifier.testTag("regex_preset_${preset.label.lowercase().replace(" ", "_")}")
                        )
                    }
                }

                OutlinedTextField(
                    value = labState.regexPattern,
                    onValueChange = { labViewModel.updateRegexPattern(it) },
                    label = { Text("Pattern") },
                    singleLine = true,
                    isError = labState.regexResult.error != null,
                    supportingText = labState.regexResult.error?.let { err -> { Text(err) } },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("regex_pattern_input")
                )

                // Flags
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = labState.regexIgnoreCase,
                        onClick = { labViewModel.toggleRegexIgnoreCase() },
                        label = { Text("i (Case)") },
                        modifier = Modifier.testTag("regex_flag_i")
                    )
                    FilterChip(
                        selected = labState.regexMultiline,
                        onClick = { labViewModel.toggleRegexMultiline() },
                        label = { Text("m (Multi)") },
                        modifier = Modifier.testTag("regex_flag_m")
                    )
                    FilterChip(
                        selected = labState.regexDotAll,
                        onClick = { labViewModel.toggleRegexDotAll() },
                        label = { Text("s (DotAll)") },
                        modifier = Modifier.testTag("regex_flag_s")
                    )
                }

                OutlinedTextField(
                    value = labState.regexSampleText,
                    onValueChange = { labViewModel.updateRegexSample(it) },
                    label = { Text("Sample text") },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("regex_sample_input")
                )

                // Highlighted preview
                if (labState.regexResult.error == null && labState.regexSampleText.isNotEmpty()) {
                    val highlightBg = MaterialTheme.colorScheme.primaryContainer
                    val highlightFg = MaterialTheme.colorScheme.onPrimaryContainer
                    val annotated = remember(
                        labState.regexSampleText,
                        labState.regexResult.matches,
                        highlightBg,
                        highlightFg
                    ) {
                        buildAnnotatedString {
                            append(labState.regexSampleText)
                            labState.regexResult.matches.forEach { m ->
                                if (m.start in 0..labState.regexSampleText.length &&
                                    m.end in m.start..labState.regexSampleText.length &&
                                    m.end > m.start
                                ) {
                                    addStyle(
                                        SpanStyle(
                                            background = highlightBg,
                                            color = highlightFg,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        m.start,
                                        m.end
                                    )
                                }
                            }
                        }
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = annotated,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                if (labState.regexResult.matches.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        labState.regexResult.matches.take(6).forEachIndexed { idx, m ->
                            val grp = if (m.groups.isNotEmpty()) " • groups: ${m.groups.joinToString()}" else ""
                            Text(
                                text = "${idx + 1}. \"${m.fullMatch}\" [${m.start}..${m.end}]$grp",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Markdown Editor & Live Preview
        PrecisionCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.Description,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Markdown Editor & Preview",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Live preview with safe HTML & PDF export",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !showMarkdownPreview,
                        onClick = { showMarkdownPreview = false },
                        label = { Text("Write") },
                        modifier = Modifier.testTag("md_mode_write")
                    )
                    FilterChip(
                        selected = showMarkdownPreview,
                        onClick = { showMarkdownPreview = true },
                        label = { Text("Preview") },
                        modifier = Modifier.testTag("md_mode_preview")
                    )
                }

                OutlinedTextField(
                    value = labState.markdownInput,
                    onValueChange = { labViewModel.updateMarkdownInput(it) },
                    label = { Text("Markdown source") },
                    minLines = 4,
                    maxLines = 10,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("md_source_input")
                )

                if (showMarkdownPreview) {
                    val blocks = remember(labState.markdownInput) {
                        ProToolsUtils.parseMarkdown(labState.markdownInput)
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        MarkdownPreviewContent(blocks = blocks)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            labViewModel.exportMarkdownToPdf { pdf ->
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/pdf"
                                    putExtra(Intent.EXTRA_STREAM, pdf.uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(intent, "Share Markdown PDF"))
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("md_export_pdf")
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("PDF")
                    }

                    FilledTonalButton(
                        onClick = {
                            labViewModel.exportMarkdownToHtml { html ->
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/html"
                                    putExtra(Intent.EXTRA_STREAM, html.uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(intent, "Share HTML"))
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("md_export_html")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("HTML")
                    }

                    OutlinedButton(
                        onClick = {
                            val html = ProToolsUtils.markdownToSafeHtmlDocument("ToolCuts Note", labState.markdownInput)
                            copyToClipboard(context, "Markdown HTML", html)
                        },
                        modifier = Modifier.testTag("md_copy_html")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy HTML", modifier = Modifier.size(18.dp))
                    }
                }

                labState.markdownExportStatus?.let { status ->
                    Text(
                        text = status,
                        style = MaterialTheme.typography.labelSmall,
                        color = SignalGreen
                    )
                }
            }
        }
    }
}

@Composable
private fun MarkdownPreviewContent(blocks: List<MarkdownBlock>) {
    val accent = MaterialTheme.colorScheme.primary
    val codeBg = MaterialTheme.colorScheme.surface
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (blocks.isEmpty()) {
            Text(
                text = "Start typing Markdown to preview...",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@Column
        }
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> Text(
                    text = renderInlineMarkdown(block.text, accent, codeBg),
                    style = when (block.level) {
                        1 -> MaterialTheme.typography.titleLarge
                        2 -> MaterialTheme.typography.titleMedium
                        else -> MaterialTheme.typography.titleSmall
                    },
                    fontWeight = FontWeight.Bold
                )
                is MarkdownBlock.Paragraph -> Text(
                    text = renderInlineMarkdown(block.text, accent, codeBg),
                    style = MaterialTheme.typography.bodySmall
                )
                is MarkdownBlock.BulletItem -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("•", color = accent, fontWeight = FontWeight.Bold)
                    Text(
                        text = renderInlineMarkdown(block.text, accent, codeBg),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                is MarkdownBlock.NumberedItem -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${block.number}.", color = accent, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                    Text(
                        text = renderInlineMarkdown(block.text, accent, codeBg),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                is MarkdownBlock.Quote -> Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .background(accent.copy(alpha = 0.08f))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(18.dp)
                            .background(accent)
                    )
                    Text(
                        text = renderInlineMarkdown(block.text, accent, codeBg),
                        style = MaterialTheme.typography.bodySmall,
                        fontStyle = FontStyle.Italic
                    )
                }
                is MarkdownBlock.CodeBlock -> Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = codeBg
                ) {
                    Text(
                        text = block.code,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.padding(10.dp)
                    )
                }
                MarkdownBlock.Divider -> HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            }
        }
    }
}

private fun renderInlineMarkdown(
    raw: String,
    accent: androidx.compose.ui.graphics.Color,
    codeBg: androidx.compose.ui.graphics.Color
) = buildAnnotatedString {
    val tokenRegex = Regex("""(\*\*[^*]+\*\*|\*[^*]+\*|`[^`]+`|\[[^]]+]\([^)]+\))""")
    var cursor = 0
    for (match in tokenRegex.findAll(raw)) {
        if (match.range.first > cursor) {
            append(raw.substring(cursor, match.range.first))
        }
        val token = match.value
        when {
            token.startsWith("**") && token.endsWith("**") -> {
                val start = length
                append(token.removeSurrounding("**"))
                addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, length)
            }
            token.startsWith("*") && token.endsWith("*") -> {
                val start = length
                append(token.removeSurrounding("*"))
                addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, length)
            }
            token.startsWith("`") && token.endsWith("`") -> {
                val start = length
                append(token.removeSurrounding("`"))
                addStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg), start, length)
            }
            token.startsWith("[") -> {
                val label = token.substringAfter("[").substringBefore("]")
                val start = length
                append(label)
                addStyle(SpanStyle(color = accent, textDecoration = TextDecoration.Underline), start, length)
            }
            else -> append(token)
        }
        cursor = match.range.last + 1
    }
    if (cursor < raw.length) {
        append(raw.substring(cursor))
    }
}
