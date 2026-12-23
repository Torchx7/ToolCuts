package com.example.core

import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import kotlin.math.abs

data class CronExplanationResult(
    val valid: Boolean = false,
    val explanation: String = "",
    val nextRunsUtc: List<String> = emptyList(),
    val nextRunsLocal: List<String> = emptyList(),
    val error: String? = null
)

enum class IdFormat(val label: String) {
    UUID_V4("UUID v4"),
    ULID("ULID"),
    NANO_ID("NanoID")
}

data class ChmodState(
    val ownerRead: Boolean = true,
    val ownerWrite: Boolean = true,
    val ownerExec: Boolean = true,
    val groupRead: Boolean = true,
    val groupWrite: Boolean = false,
    val groupExec: Boolean = true,
    val otherRead: Boolean = true,
    val otherWrite: Boolean = false,
    val otherExec: Boolean = true
) {
    val ownerOctal: Int get() = (if (ownerRead) 4 else 0) + (if (ownerWrite) 2 else 0) + (if (ownerExec) 1 else 0)
    val groupOctal: Int get() = (if (groupRead) 4 else 0) + (if (groupWrite) 2 else 0) + (if (groupExec) 1 else 0)
    val otherOctal: Int get() = (if (otherRead) 4 else 0) + (if (otherWrite) 2 else 0) + (if (otherExec) 1 else 0)
    val octalString: String get() = "$ownerOctal$groupOctal$otherOctal"
    val symbolicString: String
        get() = buildString {
            append('-')
            append(if (ownerRead) 'r' else '-'); append(if (ownerWrite) 'w' else '-'); append(if (ownerExec) 'x' else '-')
            append(if (groupRead) 'r' else '-'); append(if (groupWrite) 'w' else '-'); append(if (groupExec) 'x' else '-')
            append(if (otherRead) 'r' else '-'); append(if (otherWrite) 'w' else '-'); append(if (otherExec) 'x' else '-')
        }
    val commandExample: String get() = "chmod $octalString target_file"
}

enum class BitwiseOp(val label: String, val symbol: String) {
    AND("AND", "&"),
    OR("OR", "|"),
    XOR("XOR", "^"),
    NOT_A("NOT A", "~"),
    SHL("SHL", "<<"),
    SHR("SHR", ">>")
}

data class BaseConversionResult(
    val value: Long = 0L,
    val bin: String = "0",
    val binGrouped: String = "0000",
    val oct: String = "0",
    val dec: String = "0",
    val hex: String = "0",
    val error: String? = null
)

object DevProUtils {

    private val secureRandom = SecureRandom()
    private const val CROCKFORD_BASE32 = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    private const val NANO_ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz_-"

    private val MONTH_NAMES = mapOf(
        "JAN" to 1, "FEB" to 2, "MAR" to 3, "APR" to 4, "MAY" to 5, "JUN" to 6,
        "JUL" to 7, "AUG" to 8, "SEP" to 9, "OCT" to 10, "NOV" to 11, "DEC" to 12
    )
    private val DOW_NAMES = mapOf(
        "SUN" to 0, "MON" to 1, "TUE" to 2, "WED" to 3, "THU" to 4, "FRI" to 5, "SAT" to 6
    )
    private val DOW_LABELS = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
    private val MONTH_LABELS = listOf("", "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    // --- 1. Cron Expression Explainer & Next Runs ---

    fun explainCron(
        rawExpression: String,
        fromEpochMs: Long = System.currentTimeMillis(),
        count: Int = 5
    ): CronExplanationResult {
        val parts = rawExpression.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (parts.size != 5) {
            return CronExplanationResult(error = "Enter 5 fields: minute hour day-of-month month day-of-week")
        }
        return try {
            val mins = parseCronField(parts[0], 0, 59, emptyMap())
            val hours = parseCronField(parts[1], 0, 23, emptyMap())
            val doms = parseCronField(parts[2], 1, 31, emptyMap())
            val months = parseCronField(parts[3], 1, 12, MONTH_NAMES)
            val dows = parseCronField(parts[4], 0, 6, DOW_NAMES, wrapSevenToZero = true)

            val explanation = buildCronSentence(parts, mins, hours, doms, months, dows)

            val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                timeInMillis = fromEpochMs
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                add(Calendar.MINUTE, 1)
            }
            val fmtUtc = SimpleDateFormat("EEE, yyyy-MM-dd HH:mm 'UTC'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val fmtLocal = SimpleDateFormat("EEE, yyyy-MM-dd HH:mm z", Locale.US).apply {
                timeZone = TimeZone.getDefault()
            }

            val nextUtc = mutableListOf<String>()
            val nextLocal = mutableListOf<String>()
            val domIsWild = parts[2] == "*"
            val dowIsWild = parts[4] == "*"
            val targetCount = count.coerceIn(1, 12)
            var guard = 0
            // Search up to ~4 years (in bounded smart jumps)
            while (nextUtc.size < targetCount && guard < 200_000) {
                guard++
                val month1Based = cal.get(Calendar.MONTH) + 1
                if (month1Based !in months) {
                    cal.add(Calendar.MONTH, 1)
                    cal.set(Calendar.DAY_OF_MONTH, 1)
                    cal.set(Calendar.HOUR_OF_DAY, 0)
                    cal.set(Calendar.MINUTE, 0)
                    continue
                }
                val dom = cal.get(Calendar.DAY_OF_MONTH)
                val dow0 = cal.get(Calendar.DAY_OF_WEEK) - 1 // Sunday=0..Saturday=6
                val dayMatches = when {
                    domIsWild && dowIsWild -> true
                    domIsWild -> dow0 in dows
                    dowIsWild -> dom in doms
                    else -> (dom in doms) || (dow0 in dows)
                }
                if (!dayMatches) {
                    cal.add(Calendar.DAY_OF_MONTH, 1)
                    cal.set(Calendar.HOUR_OF_DAY, 0)
                    cal.set(Calendar.MINUTE, 0)
                    continue
                }
                val hr = cal.get(Calendar.HOUR_OF_DAY)
                if (hr !in hours) {
                    cal.add(Calendar.HOUR_OF_DAY, 1)
                    cal.set(Calendar.MINUTE, 0)
                    continue
                }
                val min = cal.get(Calendar.MINUTE)
                if (min !in mins) {
                    cal.add(Calendar.MINUTE, 1)
                    continue
                }
                nextUtc.add(fmtUtc.format(cal.time))
                nextLocal.add(fmtLocal.format(cal.time))
                cal.add(Calendar.MINUTE, 1)
            }

            if (nextUtc.isEmpty()) {
                return CronExplanationResult(error = "No matching runs found within the search window.")
            }
            CronExplanationResult(
                valid = true,
                explanation = explanation,
                nextRunsUtc = nextUtc,
                nextRunsLocal = nextLocal
            )
        } catch (e: Exception) {
            CronExplanationResult(error = e.message ?: "Invalid cron expression.")
        }
    }

    private fun parseCronField(
        token: String,
        min: Int,
        max: Int,
        names: Map<String, Int>,
        wrapSevenToZero: Boolean = false
    ): Set<Int> {
        val result = sortedSetOf<Int>()
        for (part in token.uppercase(Locale.US).split(",")) {
            val clean = part.trim()
            require(clean.isNotEmpty()) { "Empty token in cron field '$token'" }
            val stepSplit = clean.split("/")
            require(stepSplit.size <= 2) { "Invalid step syntax '$clean'" }
            val step = if (stepSplit.size == 2) {
                stepSplit[1].toIntOrNull()?.takeIf { it > 0 } ?: error("Invalid step '$clean'")
            } else 1
            val rangePart = stepSplit[0]
            val (start, end) = when {
                rangePart == "*" -> min to max
                rangePart.contains("-") -> {
                    val ab = rangePart.split("-")
                    require(ab.size == 2) { "Invalid range '$rangePart'" }
                    val a = resolveCronToken(ab[0], names, min, if (wrapSevenToZero) 7 else max)
                    val b = resolveCronToken(ab[1], names, min, if (wrapSevenToZero) 7 else max)
                    require(a <= b) { "Range start > end in '$rangePart'" }
                    a to b
                }
                else -> {
                    val v = resolveCronToken(rangePart, names, min, if (wrapSevenToZero) 7 else max)
                    if (stepSplit.size == 2) v to max else v to v
                }
            }
            var cur = start
            while (cur <= end) {
                result.add(if (wrapSevenToZero && cur == 7) 0 else cur)
                cur += step
            }
        }
        require(result.isNotEmpty()) { "Field '$token' produced no valid values" }
        return result
    }

    private fun resolveCronToken(raw: String, names: Map<String, Int>, min: Int, max: Int): Int {
        val v = names[raw] ?: raw.toIntOrNull() ?: error("Invalid cron value '$raw'")
        require(v in min..max) { "Value $v out of range $min..$max" }
        return v
    }

    private fun buildCronSentence(
        parts: List<String>,
        mins: Set<Int>,
        hours: Set<Int>,
        doms: Set<Int>,
        months: Set<Int>,
        dows: Set<Int>
    ): String {
        val timeDesc = when {
            parts[0] == "*" && parts[1] == "*" -> "Every minute"
            parts[0].startsWith("*/") && parts[1] == "*" -> "Every ${parts[0].removePrefix("*/")} minutes"
            parts[1] == "*" -> "At minute ${mins.joinToString(", ")} of every hour"
            parts[0] == "0" && parts[1].startsWith("*/") -> "Every ${parts[1].removePrefix("*/")} hours"
            mins.size == 1 && hours.size == 1 -> String.format(Locale.US, "At %02d:%02d", hours.first(), mins.first())
            else -> "At min [${parts[0]}], hour [${parts[1]}]"
        }
        val monthDesc = if (parts[3] == "*") "" else " in ${months.joinToString(", ") { MONTH_LABELS[it] }}"
        val domDesc = if (parts[2] == "*") "" else " on day ${doms.joinToString(", ")}"
        val dowDesc = if (parts[4] == "*") "" else " on ${dows.joinToString(", ") { DOW_LABELS[it] }}"
        return "$timeDesc$domDesc$dowDesc$monthDesc (UTC)"
    }

    // --- 2. UUID / ULID / NanoID Generator ---

    fun generateIds(
        format: IdFormat,
        count: Int = 5,
        uppercase: Boolean = false,
        stripDashes: Boolean = false,
        nanoLength: Int = 21,
        nowMs: Long = System.currentTimeMillis()
    ): List<String> {
        val safeCount = count.coerceIn(1, 30)
        return List(safeCount) { idx ->
            when (format) {
                IdFormat.UUID_V4 -> {
                    var id = UUID.randomUUID().toString()
                    if (stripDashes) id = id.replace("-", "")
                    if (uppercase) id = id.uppercase(Locale.US)
                    id
                }
                IdFormat.ULID -> {
                    val ulid = generateUlid(nowMs + idx.coerceAtMost(0))
                    if (uppercase) ulid else ulid
                }
                IdFormat.NANO_ID -> {
                    val len = nanoLength.coerceIn(6, 48)
                    val sb = StringBuilder(len)
                    repeat(len) {
                        sb.append(NANO_ALPHABET[secureRandom.nextInt(NANO_ALPHABET.length)])
                    }
                    if (uppercase) sb.toString().uppercase(Locale.US) else sb.toString()
                }
            }
        }
    }

    fun generateUlid(timestampMs: Long = System.currentTimeMillis()): String {
        val sb = StringBuilder(26)
        // 48-bit ms timestamp -> 10 Crockford Base32 chars
        var ts = timestampMs.coerceAtLeast(0L)
        val tsChars = CharArray(10)
        for (i in 9 downTo 0) {
            tsChars[i] = CROCKFORD_BASE32[(ts and 0x1F).toInt()]
            ts = ts ushr 5
        }
        sb.append(tsChars)
        // 80-bit random -> 16 Crockford Base32 chars
        val rand = ByteArray(10)
        secureRandom.nextBytes(rand)
        var buffer = 0
        var bits = 0
        var emitted = 0
        for (b in rand) {
            buffer = (buffer shl 8) or (b.toInt() and 0xFF)
            bits += 8
            while (bits >= 5 && emitted < 16) {
                bits -= 5
                sb.append(CROCKFORD_BASE32[(buffer shr bits) and 0x1F])
                emitted++
            }
        }
        while (sb.length < 26) sb.append('0')
        return sb.toString()
    }

    // --- 3. Chmod Permission Calculator ---

    fun chmodFromOctal(raw: String): Result<ChmodState> = runCatching {
        val trimmed = raw.trim().let { if (it.length == 4 && it.startsWith("0")) it.drop(1) else it }
        require(trimmed.length == 3 && trimmed.all { it in '0'..'7' }) {
            "Enter 3 octal digits (0-7), e.g. 755 or 644."
        }
        val o = trimmed[0].digitToInt()
        val g = trimmed[1].digitToInt()
        val x = trimmed[2].digitToInt()
        ChmodState(
            ownerRead = (o and 4) != 0, ownerWrite = (o and 2) != 0, ownerExec = (o and 1) != 0,
            groupRead = (g and 4) != 0, groupWrite = (g and 2) != 0, groupExec = (g and 1) != 0,
            otherRead = (x and 4) != 0, otherWrite = (x and 2) != 0, otherExec = (x and 1) != 0
        )
    }

    // --- 4. Number Base Converter & Bitwise Lab ---

    fun parseNumberBase(raw: String, radix: Int): BaseConversionResult {
        val clean = raw.trim()
            .removePrefix("0x").removePrefix("0X")
            .removePrefix("0b").removePrefix("0B")
            .removePrefix("0o").removePrefix("0O")
            .replace("_", "")
            .replace(" ", "")
        if (clean.isEmpty()) {
            return BaseConversionResult(error = "Enter a value.")
        }
        return try {
            val v = clean.toLong(radix)
            val bin = if (v >= 0) java.lang.Long.toBinaryString(v) else java.lang.Long.toBinaryString(v)
            val padLen = ((bin.length + 3) / 4) * 4
            val grouped = bin.padStart(padLen, '0').chunked(4).joinToString(" ")
            BaseConversionResult(
                value = v,
                bin = bin,
                binGrouped = grouped,
                oct = java.lang.Long.toOctalString(v),
                dec = v.toString(),
                hex = java.lang.Long.toHexString(v).uppercase(Locale.US)
            )
        } catch (_: NumberFormatException) {
            BaseConversionResult(error = "Invalid base-$radix number (max signed 64-bit).")
        }
    }

    fun computeBitwise(a: Long, b: Long, op: BitwiseOp): BaseConversionResult {
        val result = when (op) {
            BitwiseOp.AND -> a and b
            BitwiseOp.OR -> a or b
            BitwiseOp.XOR -> a xor b
            BitwiseOp.NOT_A -> a.inv()
            BitwiseOp.SHL -> a shl (abs(b).toInt() and 63)
            BitwiseOp.SHR -> a ushr (abs(b).toInt() and 63)
        }
        return parseNumberBase(result.toString(), 10)
    }
}
