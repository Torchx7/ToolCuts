package com.example.core

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class WorldClockEntry(
    val city: String,
    val zoneId: String,
    val timeText: String,
    val offsetLabel: String
)

enum class DiffLineKind { SAME, ADDED, REMOVED }

data class DiffLine(
    val kind: DiffLineKind,
    val text: String
)

data class DiffReport(
    val lines: List<DiffLine> = emptyList(),
    val addedCount: Int = 0,
    val removedCount: Int = 0,
    val unchangedCount: Int = 0
)

data class CsvTablePreview(
    val headers: List<String> = emptyList(),
    val rows: List<List<String>> = emptyList()
)

object DevProductivityUtils {

    val WORLD_CLOCK_ZONES: List<Pair<String, String>> = listOf(
        "UTC" to "UTC",
        "New York" to "America/New_York",
        "London" to "Europe/London",
        "Johannesburg" to "Africa/Johannesburg",
        "Dubai" to "Asia/Dubai",
        "Tokyo" to "Asia/Tokyo",
        "Sydney" to "Australia/Sydney"
    )

    fun parseEpochToMillis(raw: String): Result<Long> = runCatching {
        val clean = raw.trim()
        require(clean.isNotEmpty()) { "Enter a Unix timestamp (seconds or ms)" }
        val num = clean.toLongOrNull() ?: error("Timestamp must be an integer")
        // Values >= 1e11 are treated as milliseconds; otherwise seconds
        if (kotlin.math.abs(num) >= 100_000_000_000L) num else num * 1000L
    }

    fun formatMillisUtc(epochMs: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date(epochMs))
    }

    fun formatMillisLocal(epochMs: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US)
        fmt.timeZone = TimeZone.getDefault()
        return fmt.format(Date(epochMs))
    }

    fun parseIsoToEpochMs(raw: String): Result<Long> = runCatching {
        val clean = raw.trim()
        val formats = listOf(
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd HH:mm",
            "yyyy-MM-dd"
        )
        for (pattern in formats) {
            try {
                val fmt = SimpleDateFormat(pattern, Locale.US).apply {
                    isLenient = false
                    timeZone = if (pattern.contains("'Z'")) TimeZone.getTimeZone("UTC") else TimeZone.getDefault()
                }
                val date = fmt.parse(clean)
                if (date != null) return@runCatching date.time
            } catch (_: Exception) {
                // Try next pattern
            }
        }
        error("Use format YYYY-MM-DD HH:MM:SS or YYYY-MM-DDTHH:MM:SSZ")
    }

    fun buildWorldClocks(epochMs: Long): List<WorldClockEntry> {
        val date = Date(epochMs)
        return WORLD_CLOCK_ZONES.map { (city, zoneId) ->
            val tz = TimeZone.getTimeZone(zoneId)
            val fmt = SimpleDateFormat("EEE HH:mm", Locale.US).apply { timeZone = tz }
            val offsetMin = tz.getOffset(epochMs) / 60000
            val sign = if (offsetMin >= 0) "+" else "-"
            val absMin = kotlin.math.abs(offsetMin)
            val h = absMin / 60
            val m = absMin % 60
            val offsetLabel = if (m == 0) "UTC$sign$h" else String.format(Locale.US, "UTC%s%d:%02d", sign, h, m)
            WorldClockEntry(
                city = city,
                zoneId = zoneId,
                timeText = fmt.format(date),
                offsetLabel = offsetLabel
            )
        }
    }

    fun computeLineDiff(leftText: String, rightText: String): DiffReport {
        val a = if (leftText.isEmpty()) emptyList() else leftText.replace("\r\n", "\n").split("\n")
        val b = if (rightText.isEmpty()) emptyList() else rightText.replace("\r\n", "\n").split("\n")

        // Bound LCS DP table to stay instant on mobile
        val n = a.size
        val m = b.size
        if (n * m > 40_000) {
            val out = mutableListOf<DiffLine>()
            val max = maxOf(n, m)
            var add = 0; var rem = 0; var same = 0
            for (i in 0 until max) {
                val la = a.getOrNull(i)
                val lb = b.getOrNull(i)
                when {
                    la == lb && la != null -> { out.add(DiffLine(DiffLineKind.SAME, la)); same++ }
                    else -> {
                        if (la != null) { out.add(DiffLine(DiffLineKind.REMOVED, la)); rem++ }
                        if (lb != null) { out.add(DiffLine(DiffLineKind.ADDED, lb)); add++ }
                    }
                }
            }
            return DiffReport(out, add, rem, same)
        }

        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) {
            for (j in m - 1 downTo 0) {
                dp[i][j] = if (a[i] == b[j]) dp[i + 1][j + 1] + 1 else maxOf(dp[i + 1][j], dp[i][j + 1])
            }
        }

        val lines = mutableListOf<DiffLine>()
        var i = 0; var j = 0
        var added = 0; var removed = 0; var same = 0
        while (i < n && j < m) {
            when {
                a[i] == b[j] -> {
                    lines.add(DiffLine(DiffLineKind.SAME, a[i])); same++; i++; j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> {
                    lines.add(DiffLine(DiffLineKind.REMOVED, a[i])); removed++; i++
                }
                else -> {
                    lines.add(DiffLine(DiffLineKind.ADDED, b[j])); added++; j++
                }
            }
        }
        while (i < n) { lines.add(DiffLine(DiffLineKind.REMOVED, a[i])); removed++; i++ }
        while (j < m) { lines.add(DiffLine(DiffLineKind.ADDED, b[j])); added++; j++ }

        return DiffReport(lines, added, removed, same)
    }

    fun parseCsv(csv: String): CsvTablePreview {
        val clean = csv.replace("\r\n", "\n").replace("\r", "\n").trim()
        if (clean.isEmpty()) return CsvTablePreview()
        val allRows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var idx = 0
        while (idx < clean.length) {
            val ch = clean[idx]
            when {
                inQuotes -> {
                    if (ch == '"') {
                        if (idx + 1 < clean.length && clean[idx + 1] == '"') {
                            field.append('"')
                            idx++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        field.append(ch)
                    }
                }
                ch == '"' -> inQuotes = true
                ch == ',' -> {
                    row.add(field.toString().trim())
                    field.clear()
                }
                ch == '\n' -> {
                    row.add(field.toString().trim())
                    field.clear()
                    if (row.any { it.isNotEmpty() }) allRows.add(row)
                    row = mutableListOf()
                }
                else -> field.append(ch)
            }
            idx++
        }
        row.add(field.toString().trim())
        if (row.any { it.isNotEmpty() }) allRows.add(row)
        if (allRows.isEmpty()) return CsvTablePreview()
        return CsvTablePreview(
            headers = allRows.first(),
            rows = allRows.drop(1)
        )
    }

    fun csvToJson(csv: String): Result<Pair<String, CsvTablePreview>> = runCatching {
        val table = parseCsv(csv)
        require(table.headers.isNotEmpty()) { "Enter CSV text with a header row." }
        val arr = JSONArray()
        for (r in table.rows) {
            val obj = JSONObject()
            table.headers.forEachIndexed { idx, header ->
                val key = header.ifBlank { "col_${idx + 1}" }
                obj.put(key, r.getOrNull(idx).orEmpty())
            }
            arr.put(obj)
        }
        arr.toString(2) to table
    }

    fun jsonToCsv(jsonText: String): Result<Pair<String, CsvTablePreview>> = runCatching {
        val trimmed = jsonText.trim()
        require(trimmed.startsWith("[")) { "JSON must be an array of objects, e.g. [{\"a\":1}]" }
        val arr = JSONArray(trimmed)
        require(arr.length() > 0) { "JSON array is empty." }
        val headerSet = LinkedHashSet<String>()
        val objects = mutableListOf<JSONObject>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: error("Item at index $i is not a JSON object.")
            objects.add(obj)
            val keys = obj.keys()
            while (keys.hasNext()) headerSet.add(keys.next())
        }
        val headers = headerSet.toList()
        val rows = objects.map { obj ->
            headers.map { k -> if (obj.isNull(k)) "" else obj.opt(k)?.toString().orEmpty() }
        }
        fun escapeCsvCell(value: String): String =
            if (value.contains(',') || value.contains('"') || value.contains('\n')) {
                "\"${value.replace("\"", "\"\"")}\""
            } else {
                value
            }

        val csvText = buildString {
            appendLine(headers.joinToString(",") { escapeCsvCell(it) })
            rows.forEach { r ->
                appendLine(r.joinToString(",") { escapeCsvCell(it) })
            }
        }.trimEnd()
        csvText to CsvTablePreview(headers = headers, rows = rows)
    }

    fun formatCountdown(seconds: Int): String {
        val safe = seconds.coerceAtLeast(0)
        val m = safe / 60
        val s = safe % 60
        return String.format(Locale.US, "%02d:%02d", m, s)
    }
}
