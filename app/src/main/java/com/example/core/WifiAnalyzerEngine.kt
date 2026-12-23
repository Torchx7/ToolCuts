package com.example.core

import android.annotation.SuppressLint
import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import kotlin.math.abs

enum class WifiBand(val label: String) {
    BAND_2_4("2.4 GHz"),
    BAND_5("5 GHz"),
    BAND_6("6 GHz"),
    UNKNOWN("Unknown")
}

data class WifiAccessPoint(
    val ssid: String,
    val bssid: String,
    val rssiDbm: Int,
    val frequencyMhz: Int,
    val channel: Int,
    val band: WifiBand,
    val capabilities: String,
    val isConnected: Boolean = false
)

data class WifiChannelLoad(
    val channel: Int,
    val band: WifiBand,
    val apCount: Int,
    val strongestDbm: Int,
    val congestionScore: Int
)

data class WifiAnalysisReport(
    val connectedSsid: String = "—",
    val connectedBssid: String = "—",
    val connectedRssiDbm: Int = -100,
    val connectedFrequencyMhz: Int = 0,
    val connectedChannel: Int = 0,
    val connectedBand: WifiBand = WifiBand.UNKNOWN,
    val linkSpeedMbps: Int = 0,
    val accessPoints: List<WifiAccessPoint> = emptyList(),
    val channelLoads24: List<WifiChannelLoad> = emptyList(),
    val recommendedChannel24: Int = 1,
    val recommendedChannel5: Int? = null,
    val recommendationText: String = "Grant Location permission and scan to measure nearby channel crowding.",
    val scanPermissionMissing: Boolean = false,
    val wifiEnabled: Boolean = true
)

object WifiAnalyzerEngine {

    fun frequencyToChannel(freqMhz: Int): Int = when {
        freqMhz == 2484 -> 14
        freqMhz in 2412..2472 -> (freqMhz - 2407) / 5
        freqMhz in 5170..5825 -> (freqMhz - 5000) / 5
        freqMhz in 5955..7115 -> (freqMhz - 5950) / 5
        else -> 0
    }

    fun frequencyToBand(freqMhz: Int): WifiBand = when (freqMhz) {
        in 2400..2500 -> WifiBand.BAND_2_4
        in 5000..5900 -> WifiBand.BAND_5
        in 5925..7125 -> WifiBand.BAND_6
        else -> WifiBand.UNKNOWN
    }

    fun signalQualityLabel(rssiDbm: Int): String = when {
        rssiDbm >= -50 -> "Excellent"
        rssiDbm >= -60 -> "Strong"
        rssiDbm >= -70 -> "Good"
        rssiDbm >= -80 -> "Fair"
        else -> "Weak"
    }

    fun computeChannelAnalysis(
        aps: List<WifiAccessPoint>,
        connectedChannel: Int = 0,
        connectedBand: WifiBand = WifiBand.UNKNOWN
    ): Triple<List<WifiChannelLoad>, Int, Pair<Int?, String>> {
        val aps24 = aps.filter { it.band == WifiBand.BAND_2_4 && it.channel in 1..13 }
        val loads24 = (1..13).map { ch ->
            var score = 0
            var exactCount = 0
            var strongest = -100
            for (ap in aps24) {
                val dist = abs(ap.channel - ch)
                if (dist == 0) {
                    exactCount++
                    if (ap.rssiDbm > strongest) strongest = ap.rssiDbm
                }
                // 2.4 GHz channels overlap across ±4 channels
                if (dist <= 4) {
                    val weight = (5 - dist) * ((ap.rssiDbm + 100).coerceIn(5, 65) / 10)
                    score += weight.coerceAtLeast(1)
                }
            }
            WifiChannelLoad(
                channel = ch,
                band = WifiBand.BAND_2_4,
                apCount = exactCount,
                strongestDbm = strongest,
                congestionScore = score
            )
        }

        val candidates24 = listOf(1, 6, 11)
        val best24 = candidates24.minByOrNull { ch ->
            loads24.firstOrNull { it.channel == ch }?.congestionScore ?: Int.MAX_VALUE
        } ?: 1

        val aps5 = aps.filter { it.band == WifiBand.BAND_5 && it.channel > 0 }
        val common5 = listOf(36, 40, 44, 48, 149, 153, 157, 161)
        val best5 = if (aps5.isNotEmpty()) {
            common5.minByOrNull { ch ->
                aps5.count { abs(it.channel - ch) <= 4 }
            }
        } else {
            null
        }

        val advice = buildString {
            if (aps.isEmpty()) {
                append("No nearby networks visible yet. Enable Location & scan for channel congestion advice.")
            } else {
                append("Best 2.4 GHz channel: Ch $best24")
                val bestScore = loads24.firstOrNull { it.channel == best24 }?.congestionScore ?: 0
                if (connectedBand == WifiBand.BAND_2_4 && connectedChannel in 1..13) {
                    val currScore = loads24.firstOrNull { it.channel == connectedChannel }?.congestionScore ?: 0
                    if (currScore > bestScore + 6 && connectedChannel != best24) {
                        append(" (current Ch $connectedChannel is busier — switching may help)")
                    } else {
                        append(" (current Ch $connectedChannel looks clean)")
                    }
                }
                if (best5 != null) {
                    append(" • Best 5 GHz: Ch $best5")
                }
            }
        }
        return Triple(loads24, best24, best5 to advice)
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun inspect(context: Context, triggerScan: Boolean = false): WifiAnalysisReport {
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            ?: return WifiAnalysisReport(
                wifiEnabled = false,
                recommendationText = "Wi-Fi hardware is unavailable on this device."
            )

        val wifiEnabled = runCatching { wm.isWifiEnabled }.getOrDefault(false)
        if (!wifiEnabled) {
            return WifiAnalysisReport(
                wifiEnabled = false,
                recommendationText = "Turn on Wi-Fi to inspect signal strength and nearby channels."
            )
        }

        val info = runCatching { wm.connectionInfo }.getOrNull()
        val connFreq = info?.frequency?.takeIf { it > 0 } ?: 0
        val connChannel = frequencyToChannel(connFreq)
        val connBand = frequencyToBand(connFreq)
        val connRssi = info?.rssi?.takeIf { it in -120..-1 } ?: -100
        val connLinkSpeed = info?.linkSpeed?.takeIf { it > 0 } ?: 0
        val connSsidRaw = info?.ssid?.trim('"').orEmpty()
        val connSsid = if (connSsidRaw.isBlank() || connSsidRaw == "<unknown ssid>") {
            "Connected Wi-Fi"
        } else {
            connSsidRaw
        }
        val connBssid = info?.bssid?.takeIf { it != "02:00:00:00:00:00" }.orEmpty().ifBlank { "—" }

        if (triggerScan) {
            runCatching { wm.startScan() }
        }

        var missingPermission = false
        val scanResults = try {
            wm.scanResults.orEmpty()
        } catch (_: SecurityException) {
            missingPermission = true
            emptyList()
        } catch (_: Exception) {
            emptyList()
        }

        val aps = scanResults.mapNotNull { sr ->
            val freq = sr.frequency
            val ch = frequencyToChannel(freq)
            if (ch <= 0) return@mapNotNull null
            val ssid = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                sr.wifiSsid?.toString()?.trim('"').orEmpty()
            } else {
                sr.SSID.orEmpty()
            }.ifBlank { "<Hidden Network>" }
            WifiAccessPoint(
                ssid = ssid,
                bssid = sr.BSSID.orEmpty(),
                rssiDbm = sr.level,
                frequencyMhz = freq,
                channel = ch,
                band = frequencyToBand(freq),
                capabilities = sr.capabilities.orEmpty()
                    .replace("[", "")
                    .replace("]", " ")
                    .trim()
                    .ifBlank { "Open" },
                isConnected = connBssid != "—" && sr.BSSID.equals(connBssid, ignoreCase = true)
            )
        }.sortedByDescending { it.rssiDbm }

        val (loads24, best24, pair5Advice) = computeChannelAnalysis(aps, connChannel, connBand)
        val (best5, advice) = pair5Advice

        return WifiAnalysisReport(
            connectedSsid = connSsid,
            connectedBssid = connBssid,
            connectedRssiDbm = connRssi,
            connectedFrequencyMhz = connFreq,
            connectedChannel = connChannel,
            connectedBand = connBand,
            linkSpeedMbps = connLinkSpeed,
            accessPoints = aps.take(30),
            channelLoads24 = loads24,
            recommendedChannel24 = best24,
            recommendedChannel5 = best5,
            recommendationText = if (missingPermission) {
                "Grant Location permission to scan nearby Wi-Fi channels and AP congestion."
            } else {
                advice
            },
            scanPermissionMissing = missingPermission,
            wifiEnabled = true
        )
    }
}
