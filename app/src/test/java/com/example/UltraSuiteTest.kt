package com.example

import com.example.core.BitwiseOp
import com.example.core.ChmodState
import com.example.core.DevProUtils
import com.example.core.IdFormat
import com.example.core.MusicToolsEngine
import com.example.core.NetPortScannerUtils
import com.example.core.RandomizerUtils
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.sin

class UltraSuiteTest {

    // --- Cron Expression Explainer ---

    @Test
    fun `cron parser explains presets and calculates accurate next UTC runs`() {
        val baseCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            set(2026, Calendar.JANUARY, 2, 8, 30, 0) // Friday
            set(Calendar.MILLISECOND, 0)
        }
        val weekday = DevProUtils.explainCron("0 9 * * MON-FRI", baseCal.timeInMillis, count = 3)
        assertTrue(weekday.valid)
        assertNull(weekday.error)
        assertEquals(3, weekday.nextRunsUtc.size)
        assertTrue(weekday.nextRunsUtc[0].contains("2026-01-02 09:00 UTC")) // Friday
        assertTrue(weekday.nextRunsUtc[1].contains("2026-01-05 09:00 UTC")) // Skips weekend -> Monday
        assertTrue(weekday.nextRunsUtc[2].contains("2026-01-06 09:00 UTC")) // Tuesday

        val every15 = DevProUtils.explainCron("*/15 * * * *", baseCal.timeInMillis, count = 2)
        assertTrue(every15.valid)
        assertTrue(every15.explanation.contains("Every 15 minutes"))
        assertTrue(every15.nextRunsUtc[0].contains("08:45 UTC"))
        assertTrue(every15.nextRunsUtc[1].contains("09:00 UTC"))

        assertFalse(DevProUtils.explainCron("0 9 * *").valid)
        assertFalse(DevProUtils.explainCron("99 9 * * *").valid)
    }

    // --- UUID / ULID / NanoID Generator ---

    @Test
    fun `id generator produces valid UUID v4, sortable ULID, and NanoID batches`() {
        val uuids = DevProUtils.generateIds(IdFormat.UUID_V4, count = 5, uppercase = true, stripDashes = true)
        assertEquals(5, uuids.size)
        assertEquals(5, uuids.toSet().size)
        uuids.forEach { id ->
            assertEquals(32, id.length)
            assertEquals(id, id.uppercase())
            assertFalse(id.contains("-"))
        }

        val older = DevProUtils.generateUlid(timestampMs = 1_700_000_000_000L)
        val newer = DevProUtils.generateUlid(timestampMs = 1_700_000_060_000L)
        assertEquals(26, older.length)
        assertEquals(26, newer.length)
        assertTrue("ULID should be lexicographically sortable by time", newer > older)

        val nanos = DevProUtils.generateIds(IdFormat.NANO_ID, count = 4, nanoLength = 16)
        assertEquals(4, nanos.size)
        nanos.forEach { assertEquals(16, it.length) }
    }

    // --- Chmod Permission Calculator ---

    @Test
    fun `chmod calculator syncs octal and symbolic permissions`() {
        val s755 = DevProUtils.chmodFromOctal("755").getOrThrow()
        assertEquals("755", s755.octalString)
        assertEquals("-rwxr-xr-x", s755.symbolicString)
        assertEquals("chmod 755 target_file", s755.commandExample)

        val s0644 = DevProUtils.chmodFromOctal("0644").getOrThrow()
        assertEquals("644", s0644.octalString)
        assertEquals("-rw-r--r--", s0644.symbolicString)

        val s600 = ChmodState(
            ownerRead = true, ownerWrite = true, ownerExec = false,
            groupRead = false, groupWrite = false, groupExec = false,
            otherRead = false, otherWrite = false, otherExec = false
        )
        assertEquals("600", s600.octalString)
        assertEquals("-rw-------", s600.symbolicString)

        assertTrue(DevProUtils.chmodFromOctal("899").isFailure)
        assertTrue(DevProUtils.chmodFromOctal("75").isFailure)
    }

    // --- Number Base Converter & Bitwise Lab ---

    @Test
    fun `number base converter and bitwise lab calculate accurately`() {
        val dec255 = DevProUtils.parseNumberBase("255", 10)
        assertNull(dec255.error)
        assertEquals("FF", dec255.hex)
        assertEquals("377", dec255.oct)
        assertEquals("1111 1111", dec255.binGrouped)

        assertEquals("255", DevProUtils.parseNumberBase("0xFF", 16).dec)
        assertEquals("10", DevProUtils.parseNumberBase("0b1010", 2).dec)
        assertNotNull(DevProUtils.parseNumberBase("ZZZ", 16).error)

        assertEquals(8L, DevProUtils.computeBitwise(12, 10, BitwiseOp.AND).value)
        assertEquals(14L, DevProUtils.computeBitwise(12, 10, BitwiseOp.OR).value)
        assertEquals(6L, DevProUtils.computeBitwise(12, 10, BitwiseOp.XOR).value)
        assertEquals(0L.inv(), DevProUtils.computeBitwise(0, 0, BitwiseOp.NOT_A).value)
        assertEquals(16L, DevProUtils.computeBitwise(1, 4, BitwiseOp.SHL).value)
        assertEquals(2L, DevProUtils.computeBitwise(8, 2, BitwiseOp.SHR).value)
    }

    // --- TCP Port Scanner ---

    @Test
    fun `port spec parser handles lists, ranges, dedup, and errors`() {
        val ports = NetPortScannerUtils.parsePortSpec("443, 80, 8000-8002, 80").getOrThrow()
        assertEquals(listOf(80, 443, 8000, 8001, 8002), ports)
        assertTrue(NetPortScannerUtils.parsePortSpec("70000").isFailure)
        assertTrue(NetPortScannerUtils.parsePortSpec("90-80").isFailure)
    }

    @Test
    fun `tcp port scanner detects real open loopback server socket and closed port`() = runTest {
        ServerSocket(0, 5, InetAddress.getByName("127.0.0.1")).use { openSock ->
            val openPort = openSock.localPort
            // Pick a port likely closed by immediately releasing an ephemeral socket
            val closedPort = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { it.localPort }

            val summary = NetPortScannerUtils.scanPorts(
                rawHost = "127.0.0.1",
                ports = listOf(openPort, closedPort),
                timeoutMs = 350
            ).getOrThrow()

            assertEquals(2, summary.scannedCount)
            assertTrue(summary.entries.first { it.port == openPort }.isOpen)
            assertFalse(summary.entries.first { it.port == closedPort }.isOpen)
            assertTrue(summary.entries.first { it.port == openPort }.latencyMs >= 1L)
        }
    }

    // --- Metronome & Pitch Tuner ---

    @Test
    fun `pitch tuner maps frequencies to notes and detects synthesized 440Hz sine wave`() {
        val a4 = MusicToolsEngine.frequencyToNote(440f)!!
        assertEquals("A4", a4.label)
        assertTrue(a4.isInTune)
        assertEquals(0f, a4.centsOff, 0.2f)

        val c4 = MusicToolsEngine.frequencyToNote(261.63f)!!
        assertEquals("C4", c4.label)
        assertTrue(c4.isInTune)
        assertNull(MusicToolsEngine.frequencyToNote(10f))

        // Synthesize 2048 samples of 440Hz sine wave at 22050Hz
        val sampleRate = 22_050
        val wave = ShortArray(2048) { i ->
            (sin(2.0 * PI * 440.0 * i / sampleRate) * 20_000.0).toInt().toShort()
        }
        val detected = MusicToolsEngine.detectPitchHz(wave, sampleRate)
        assertNotNull("Expected 440Hz detected from sine wave", detected)
        assertEquals(440f, detected!!, 6f)

        // Silence should return null
        assertNull(MusicToolsEngine.detectPitchHz(ShortArray(2048) { 0 }, sampleRate))

        // Tap BPM: 500ms apart == 120 BPM
        assertEquals(120, MusicToolsEngine.calculateTapBpm(listOf(0L, 500L, 1000L, 1500L)))
        assertTrue(MusicToolsEngine.buildClickPcm(accent = true).isNotEmpty())
    }

    // --- Dice, Coin Flip & Decision Wheel ---

    @Test
    fun `randomizer rolls dice within bounds, flips coin, and picks wheel winner`() {
        val rolls = RandomizerUtils.rollDice(count = 6, sides = 20)
        assertEquals(6, rolls.size)
        assertTrue(rolls.all { it in 1..20 })

        val flips = List(80) { RandomizerUtils.flipCoin() }
        assertTrue("Expected both heads and tails over 80 flips", flips.contains(true) && flips.contains(false))

        val opts = RandomizerUtils.parseWheelOptions("A, B, C, B, , D")
        assertEquals(listOf("A", "B", "C", "D"), opts)
        assertEquals(0, RandomizerUtils.wheelWinnerIndex(4, 0f))
        assertEquals(3, RandomizerUtils.wheelWinnerIndex(4, 90f))
        assertEquals(2, RandomizerUtils.wheelWinnerIndex(4, 180f))
        assertEquals(1, RandomizerUtils.wheelWinnerIndex(4, 270f))
    }
}
