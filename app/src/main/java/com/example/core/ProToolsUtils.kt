package com.example.core

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException

data class RegexMatchItem(
    val fullMatch: String,
    val start: Int,
    val end: Int,
    val groups: List<String>
)

data class RegexTestResult(
    val matches: List<RegexMatchItem> = emptyList(),
    val error: String? = null
)

data class RegexPreset(
    val label: String,
    val pattern: String,
    val sampleText: String
)

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
    data class BulletItem(val text: String) : MarkdownBlock
    data class NumberedItem(val number: Int, val text: String) : MarkdownBlock
    data class Quote(val text: String) : MarkdownBlock
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock
    data object Divider : MarkdownBlock
}

data class ExportedHtmlResult(
    val uri: Uri,
    val fileName: String,
    val sizeBytes: Long
)

object ProToolsUtils {

    val regexPresets: List<RegexPreset> = listOf(
        RegexPreset(
            label = "Email",
            pattern = """[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""",
            sampleText = "Reach support@toolcuts.app or admin@example.org for help."
        ),
        RegexPreset(
            label = "URL",
            pattern = """https?://[^\s/$.?#].[^\s]*""",
            sampleText = "Docs: https://toolcuts.app/docs and http://192.168.1.1:8787/tv"
        ),
        RegexPreset(
            label = "IPv4",
            pattern = """\b(?:\d{1,3}\.){3}\d{1,3}\b""",
            sampleText = "Gateway 192.168.1.1, DNS 1.1.1.1 and local 10.0.0.42"
        ),
        RegexPreset(
            label = "Hex Color",
            pattern = """#(?:[0-9A-Fa-f]{6}|[0-9A-Fa-f]{3})\b""",
            sampleText = "Obsidian #0A0A0C, Crimson #E11D48, White #FFF"
        ),
        RegexPreset(
            label = "MAC",
            pattern = """\b(?:[0-9A-Fa-f]{2}[:-]){5}[0-9A-Fa-f]{2}\b""",
            sampleText = "Wake PC at AA:BB:CC:DD:EE:FF or router 12-34-56-78-9A-BC"
        )
    )

    fun evaluateRegex(
        patternText: String,
        sampleText: String,
        ignoreCase: Boolean = false,
        multiline: Boolean = true,
        dotAll: Boolean = false
    ): RegexTestResult {
        if (patternText.isEmpty()) return RegexTestResult()
        var flags = 0
        if (ignoreCase) flags = flags or Pattern.CASE_INSENSITIVE
        if (multiline) flags = flags or Pattern.MULTILINE
        if (dotAll) flags = flags or Pattern.DOTALL
        return try {
            val compiled = Pattern.compile(patternText, flags)
            val matcher = compiled.matcher(sampleText)
            val out = mutableListOf<RegexMatchItem>()
            var guard = 0
            while (matcher.find() && guard < 200) {
                guard++
                val groups = (1..matcher.groupCount()).map { idx -> matcher.group(idx).orEmpty() }
                out.add(
                    RegexMatchItem(
                        fullMatch = matcher.group(0).orEmpty(),
                        start = matcher.start(),
                        end = matcher.end(),
                        groups = groups
                    )
                )
                if (matcher.start() == matcher.end()) {
                    // Prevent infinite loop on zero-width matches
                    if (matcher.end() < sampleText.length) {
                        matcher.region(matcher.end() + 1, sampleText.length)
                    } else {
                        break
                    }
                }
            }
            RegexTestResult(matches = out)
        } catch (e: PatternSyntaxException) {
            RegexTestResult(error = e.description ?: "Invalid regular expression")
        }
    }

    fun parseMarkdown(markdown: String): List<MarkdownBlock> {
        val lines = markdown.replace("\r\n", "\n").split("\n")
        val blocks = mutableListOf<MarkdownBlock>()
        val paragraphBuf = mutableListOf<String>()
        var inCode = false
        var codeLang = ""
        val codeBuf = mutableListOf<String>()

        fun flushParagraph() {
            if (paragraphBuf.isNotEmpty()) {
                blocks.add(MarkdownBlock.Paragraph(paragraphBuf.joinToString(" ").trim()))
                paragraphBuf.clear()
            }
        }

        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            if (trimmed.startsWith("```")) {
                flushParagraph()
                if (!inCode) {
                    inCode = true
                    codeLang = trimmed.removePrefix("```").trim()
                    codeBuf.clear()
                } else {
                    blocks.add(MarkdownBlock.CodeBlock(codeLang, codeBuf.joinToString("\n")))
                    inCode = false
                    codeLang = ""
                    codeBuf.clear()
                }
                continue
            }

            if (inCode) {
                codeBuf.add(rawLine)
                continue
            }

            when {
                trimmed.isEmpty() -> flushParagraph()
                trimmed == "---" || trimmed == "***" || trimmed == "___" -> {
                    flushParagraph()
                    blocks.add(MarkdownBlock.Divider)
                }
                trimmed.startsWith("### ") -> {
                    flushParagraph()
                    blocks.add(MarkdownBlock.Heading(3, trimmed.removePrefix("### ").trim()))
                }
                trimmed.startsWith("## ") -> {
                    flushParagraph()
                    blocks.add(MarkdownBlock.Heading(2, trimmed.removePrefix("## ").trim()))
                }
                trimmed.startsWith("# ") -> {
                    flushParagraph()
                    blocks.add(MarkdownBlock.Heading(1, trimmed.removePrefix("# ").trim()))
                }
                trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                    flushParagraph()
                    blocks.add(MarkdownBlock.BulletItem(trimmed.drop(2).trim()))
                }
                Regex("""^\d+\.\s+.+""").matches(trimmed) -> {
                    flushParagraph()
                    val num = trimmed.substringBefore('.').toIntOrNull() ?: 1
                    val content = trimmed.substringAfter('.').trim()
                    blocks.add(MarkdownBlock.NumberedItem(num, content))
                }
                trimmed.startsWith("> ") -> {
                    flushParagraph()
                    blocks.add(MarkdownBlock.Quote(trimmed.removePrefix("> ").trim()))
                }
                else -> paragraphBuf.add(trimmed)
            }
        }

        if (inCode && codeBuf.isNotEmpty()) {
            blocks.add(MarkdownBlock.CodeBlock(codeLang, codeBuf.joinToString("\n")))
        }
        flushParagraph()
        return blocks
    }

    fun stripMarkdownToPlainText(markdown: String): String =
        parseMarkdown(markdown).joinToString("\n\n") { block ->
            when (block) {
                is MarkdownBlock.Heading -> block.text.uppercase()
                is MarkdownBlock.Paragraph -> cleanInlineMarkdown(block.text)
                is MarkdownBlock.BulletItem -> "• ${cleanInlineMarkdown(block.text)}"
                is MarkdownBlock.NumberedItem -> "${block.number}. ${cleanInlineMarkdown(block.text)}"
                is MarkdownBlock.Quote -> "\"${cleanInlineMarkdown(block.text)}\""
                is MarkdownBlock.CodeBlock -> block.code
                MarkdownBlock.Divider -> "────────────"
            }
        }

    fun cleanInlineMarkdown(text: String): String = text
        .replace(Regex("""\[([^]]+)]\(([^)]+)\)"""), "$1 ($2)")
        .replace(Regex("""\*\*(.+?)\*\*"""), "$1")
        .replace(Regex("""__(.+?)__"""), "$1")
        .replace(Regex("""\*([^*]+)\*"""), "$1")
        .replace(Regex("""`([^`]+)`"""), "$1")

    fun markdownToSafeHtmlDocument(title: String, markdown: String): String {
        val bodyHtml = buildString {
            for (block in parseMarkdown(markdown)) {
                when (block) {
                    is MarkdownBlock.Heading -> append("<h${block.level}>${formatInlineHtml(block.text)}</h${block.level}>\n")
                    is MarkdownBlock.Paragraph -> append("<p>${formatInlineHtml(block.text)}</p>\n")
                    is MarkdownBlock.BulletItem -> append("<ul><li>${formatInlineHtml(block.text)}</li></ul>\n")
                    is MarkdownBlock.NumberedItem -> append("<ol start=\"${block.number}\"><li>${formatInlineHtml(block.text)}</li></ol>\n")
                    is MarkdownBlock.Quote -> append("<blockquote>${formatInlineHtml(block.text)}</blockquote>\n")
                    is MarkdownBlock.CodeBlock -> append("<pre><code>${escapeHtml(block.code)}</code></pre>\n")
                    MarkdownBlock.Divider -> append("<hr />\n")
                }
            }
        }
        val safeTitle = escapeHtml(title.ifBlank { "ToolCuts Markdown Export" })
        return """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width,initial-scale=1" />
<title>$safeTitle</title>
<style>
  body { font-family: -apple-system, BlinkMacSystemFont, sans-serif; max-width: 760px; margin: 24px auto; padding: 0 16px; line-height: 1.6; color: #18181B; }
  h1, h2, h3 { color: #0A0A0C; }
  pre { background: #141418; color: #F4F4F5; padding: 12px; border-radius: 8px; overflow-x: auto; }
  code { background: #F4F4F5; padding: 2px 5px; border-radius: 4px; font-family: monospace; }
  pre code { background: transparent; padding: 0; }
  blockquote { border-left: 4px solid #E11D48; margin: 12px 0; padding: 4px 12px; color: #52525B; background: #FFF1F2; }
  a { color: #E11D48; }
</style>
</head>
<body>
$bodyHtml</body>
</html>"""
    }

    private fun formatInlineHtml(input: String): String {
        var out = escapeHtml(input)
        // Only allow http/https/mailto links to avoid javascript: XSS
        out = out.replace(Regex("""\[([^]]+)]\(((?:https?|mailto):[^)\s]+)\)""")) { mr ->
            "<a href=\"${mr.groupValues[2]}\">${mr.groupValues[1]}</a>"
        }
        out = out.replace(Regex("""`([^`]+)`"""), "<code>$1</code>")
        out = out.replace(Regex("""\*\*(.+?)\*\*"""), "<strong>$1</strong>")
        out = out.replace(Regex("""\*([^*]+)\*"""), "<em>$1</em>")
        return out
    }

    fun escapeHtml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    suspend fun exportMarkdownHtml(context: Context, title: String, markdown: String): Result<ExportedHtmlResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val html = markdownToSafeHtmlDocument(title, markdown)
                val dir = File(context.cacheDir, "md_exports").apply { mkdirs() }
                val fileName = "ToolCuts_Note_${System.currentTimeMillis()}.html"
                val file = File(dir, fileName)
                file.writeText(html, StandardCharsets.UTF_8)
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                ExportedHtmlResult(uri = uri, fileName = fileName, sizeBytes = file.length())
            }
        }
}
