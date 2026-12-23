package com.example.core

import java.util.Locale
import kotlin.math.pow
import kotlin.math.sqrt

data class MorsePulse(val isOn: Boolean, val durationMs: Long)

object SensorsFieldUtils {

    const val STANDARD_SEA_LEVEL_HPA = 1013.25f

    fun magneticMagnitudeUt(x: Float, y: Float, z: Float): Float =
        sqrt(x * x + y * y + z * z)

    fun metalLevelLabel(deltaUt: Float): String = when {
        deltaUt >= 120f -> "Very Strong (Magnet / Metal)"
        deltaUt >= 60f -> "Strong Anomaly"
        deltaUt >= 25f -> "Mild Anomaly"
        else -> "Normal Background"
    }

    fun luxDescription(lux: Float): String = when {
        lux < 1f -> "Pitch Dark"
        lux < 10f -> "Dim / Moonlight"
        lux < 50f -> "Warm Indoor / Evening"
        lux < 250f -> "Living Room / Cozy"
        lux < 600f -> "Bright Office / Reading"
        lux < 2000f -> "Overcast / Bright Indoor"
        lux < 15000f -> "Indirect Daylight"
        else -> "Direct Sunlight"
    }

    fun estimateAltitudeMeters(pressureHpa: Float, seaLevelHpa: Float = STANDARD_SEA_LEVEL_HPA): Float {
        if (pressureHpa <= 0f || seaLevelHpa <= 0f) return 0f
        return (44330.0 * (1.0 - (pressureHpa.toDouble() / seaLevelHpa.toDouble()).pow(1.0 / 5.255))).toFloat()
    }

    fun pressureTrendLabel(samples: List<Float>): String {
        if (samples.size < 4) return "Collecting"
        val firstAvg = samples.take(samples.size / 2).average()
        val lastAvg = samples.takeLast(samples.size / 2).average()
        val diff = lastAvg - firstAvg
        return when {
            diff >= 0.15 -> "Rising (Clearing)"
            diff <= -0.15 -> "Falling (Unsettled)"
            else -> "Steady"
        }
    }

    fun mmToPx(mm: Float, dpi: Float, calibrationScale: Float = 1f): Float =
        (mm / 25.4f) * dpi * calibrationScale

    fun pxToMm(px: Float, dpi: Float, calibrationScale: Float = 1f): Float {
        val denom = dpi * calibrationScale
        return if (denom <= 0f) 0f else (px / denom) * 25.4f
    }

    private val CHAR_TO_MORSE: Map<Char, String> = mapOf(
        'A' to ".-", 'B' to "-...", 'C' to "-.-.", 'D' to "-..", 'E' to ".",
        'F' to "..-.", 'G' to "--.", 'H' to "....", 'I' to "..", 'J' to ".---",
        'K' to "-.-", 'L' to ".-..", 'M' to "--", 'N' to "-.", 'O' to "---",
        'P' to ".--.", 'Q' to "--.-", 'R' to ".-.", 'S' to "...", 'T' to "-",
        'U' to "..-", 'V' to "...-", 'W' to ".--", 'X' to "-..-", 'Y' to "-.--",
        'Z' to "--..",
        '0' to "-----", '1' to ".----", '2' to "..---", '3' to "...--", '4' to "....-",
        '5' to ".....", '6' to "-....", '7' to "--...", '8' to "---..", '9' to "----.",
        '.' to ".-.-.-", ',' to "--..--", '?' to "..--..", '!' to "-.-.--",
        '-' to "-....-", '/' to "-..-.", '@' to ".--.-."
    )

    private val MORSE_TO_CHAR: Map<String, Char> =
        CHAR_TO_MORSE.entries.associate { (k, v) -> v to k }

    fun textToMorse(input: String): String {
        val words = input.trim().uppercase(Locale.US).split(Regex("\\s+")).filter { it.isNotEmpty() }
        return words.joinToString(" / ") { word ->
            word.mapNotNull { CHAR_TO_MORSE[it] }.joinToString(" ")
        }
    }

    fun morseToText(morse: String): String {
        val trimmed = morse.trim()
        if (trimmed.isEmpty()) return ""
        val words = trimmed.split(Regex("\\s*/\\s*|\\s{3,}"))
        return words.joinToString(" ") { word ->
            word.trim().split(Regex("\\s+"))
                .filter { it.isNotEmpty() }
                .map { MORSE_TO_CHAR[it] ?: '?' }
                .joinToString("")
        }
    }

    fun buildMorsePulses(morse: String, unitMs: Long = 110L): List<MorsePulse> {
        val u = unitMs.coerceIn(40L, 400L)
        val pulses = mutableListOf<MorsePulse>()
        val words = morse.trim().split(Regex("\\s*/\\s*"))
        words.forEachIndexed { wIdx, word ->
            val letters = word.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            letters.forEachIndexed { lIdx, letter ->
                letter.forEachIndexed { sIdx, sym ->
                    when (sym) {
                        '.' -> pulses.add(MorsePulse(true, u))
                        '-' -> pulses.add(MorsePulse(true, u * 3))
                    }
                    if (sIdx < letter.lastIndex) pulses.add(MorsePulse(false, u))
                }
                if (lIdx < letters.lastIndex) pulses.add(MorsePulse(false, u * 3))
            }
            if (wIdx < words.lastIndex) pulses.add(MorsePulse(false, u * 7))
        }
        return pulses
    }
}
