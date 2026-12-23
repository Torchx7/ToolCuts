package com.example.core

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlin.math.pow

data class DeviceHealthSnapshot(
    val manufacturerModel: String,
    val androidVersion: String,
    val sdkInt: Int,
    val abi: String,
    val batteryPercent: Int,
    val batteryStatus: String,
    val batteryTempC: Float?,
    val batteryVoltageMv: Int?,
    val batteryHealth: String,
    val ramUsedBytes: Long,
    val ramTotalBytes: Long,
    val storageFreeBytes: Long,
    val storageTotalBytes: Long,
    val screenResolution: String,
    val densityDpi: Int
)

data class SubnetInfo(
    val cidrInput: String,
    val networkAddress: String,
    val broadcastAddress: String,
    val subnetMask: String,
    val wildcardMask: String,
    val firstUsableHost: String,
    val lastUsableHost: String,
    val totalAddresses: Long,
    val usableHosts: Long,
    val ipClass: String,
    val isPrivate: Boolean
)

data class JsonToolResult(
    val formatted: String = "",
    val summary: String = "",
    val error: String? = null
)

data class ColorContrastResult(
    val hex: String,
    val rgbText: String,
    val contrastOnWhite: Double,
    val contrastOnBlack: Double,
    val whitePassesAA: Boolean,
    val blackPassesAA: Boolean,
    val whitePassesAAA: Boolean,
    val blackPassesAAA: Boolean
)

object DevAndDeviceUtils {

    fun readDeviceSnapshot(context: Context): DeviceHealthSnapshot {
        val batteryIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()

        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else -1

        val status = when (batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"
            BatteryManager.BATTERY_STATUS_FULL -> "Full"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "Discharging"
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Not Charging"
            else -> "Unknown"
        }

        val tempRaw = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val tempC = if (tempRaw != Int.MIN_VALUE) tempRaw / 10f else null

        val voltageRaw = batteryIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) ?: -1
        val voltageMv = if (voltageRaw > 0) voltageRaw else null

        val health = when (batteryIntent?.getIntExtra(BatteryManager.EXTRA_HEALTH, -1)) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over Voltage"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            else -> "Normal"
        }

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        runCatching { am?.getMemoryInfo(memInfo) }
        val ramTotal = memInfo.totalMem.coerceAtLeast(0L)
        val ramUsed = (ramTotal - memInfo.availMem).coerceAtLeast(0L)

        val (storageFree, storageTotal) = runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            stat.availableBytes to stat.totalBytes
        }.getOrDefault(0L to 0L)

        val dm = context.resources.displayMetrics
        val model = listOfNotNull(
            Build.MANUFACTURER?.takeIf { it.isNotBlank() }?.replaceFirstChar { it.uppercase(Locale.US) },
            Build.MODEL?.takeIf { it.isNotBlank() }
        ).joinToString(" ").ifBlank { "Android Device" }

        return DeviceHealthSnapshot(
            manufacturerModel = model,
            androidVersion = Build.VERSION.RELEASE ?: "?",
            sdkInt = Build.VERSION.SDK_INT,
            abi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty().ifBlank { "unknown" },
            batteryPercent = batteryPct,
            batteryStatus = status,
            batteryTempC = tempC,
            batteryVoltageMv = voltageMv,
            batteryHealth = health,
            ramUsedBytes = ramUsed,
            ramTotalBytes = ramTotal,
            storageFreeBytes = storageFree,
            storageTotalBytes = storageTotal,
            screenResolution = "${dm.widthPixels} × ${dm.heightPixels} px",
            densityDpi = dm.densityDpi
        )
    }

    fun calculateSubnet(rawInput: String): Result<SubnetInfo> = runCatching {
        val cleaned = rawInput.trim()
        require(cleaned.isNotEmpty()) { "Enter an IPv4 CIDR like 192.168.1.10/24" }
        val parts = cleaned.split("/")
        val ipStr = parts[0].trim()
        val prefix = if (parts.size == 2) {
            parts[1].trim().toIntOrNull() ?: error("Invalid CIDR prefix (use 0–32)")
        } else {
            24
        }
        require(prefix in 0..32) { "CIDR prefix must be between 0 and 32" }

        val octets = ipStr.split(".")
        require(octets.size == 4) { "Enter a valid IPv4 address (4 octets)" }
        val parsed = octets.map {
            val n = it.toIntOrNull() ?: error("Invalid octet '$it'")
            require(n in 0..255) { "Octet '$n' must be 0–255" }
            n
        }

        val ipInt = (parsed[0].toLong() shl 24) or
            (parsed[1].toLong() shl 16) or
            (parsed[2].toLong() shl 8) or
            parsed[3].toLong()
        val maskLong = if (prefix == 0) 0L else (0xFFFFFFFFL shl (32 - prefix)) and 0xFFFFFFFFL
        val wildcardLong = maskLong.inv() and 0xFFFFFFFFL
        val networkLong = ipInt and maskLong
        val broadcastLong = networkLong or wildcardLong

        val total = 1L shl (32 - prefix)
        val (firstUsable, lastUsable, usableCount) = when (prefix) {
            32 -> Triple(networkLong, networkLong, 1L)
            31 -> Triple(networkLong, broadcastLong, 2L)
            else -> Triple(networkLong + 1L, broadcastLong - 1L, (total - 2L).coerceAtLeast(0L))
        }

        val ipClass = when (parsed[0]) {
            in 0..127 -> "Class A"
            in 128..191 -> "Class B"
            in 192..223 -> "Class C"
            in 224..239 -> "Class D (Multicast)"
            else -> "Class E (Reserved)"
        }
        val isPrivate = (parsed[0] == 10) ||
            (parsed[0] == 172 && parsed[1] in 16..31) ||
            (parsed[0] == 192 && parsed[1] == 168) ||
            (parsed[0] == 127)

        SubnetInfo(
            cidrInput = "${formatIpv4(ipInt)}/$prefix",
            networkAddress = formatIpv4(networkLong),
            broadcastAddress = formatIpv4(broadcastLong),
            subnetMask = formatIpv4(maskLong),
            wildcardMask = formatIpv4(wildcardLong),
            firstUsableHost = formatIpv4(firstUsable),
            lastUsableHost = formatIpv4(lastUsable),
            totalAddresses = total,
            usableHosts = usableCount,
            ipClass = ipClass,
            isPrivate = isPrivate
        )
    }

    private fun formatIpv4(value: Long): String =
        "${(value shr 24) and 0xFF}.${(value shr 16) and 0xFF}.${(value shr 8) and 0xFF}.${value and 0xFF}"

    fun encodeBase64(input: String): String =
        Base64.encodeToString(input.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)

    fun decodeBase64(input: String): Result<String> = runCatching {
        val decoded = Base64.decode(input.trim(), Base64.DEFAULT)
        String(decoded, StandardCharsets.UTF_8)
    }

    fun encodeUrl(input: String): String =
        URLEncoder.encode(input, StandardCharsets.UTF_8.name())

    fun decodeUrl(input: String): Result<String> = runCatching {
        URLDecoder.decode(input, StandardCharsets.UTF_8.name())
    }

    fun formatJson(raw: String, indentSpaces: Int = 2): JsonToolResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return JsonToolResult(error = "Paste JSON text to validate or format.")
        return try {
            when {
                trimmed.startsWith("{") -> {
                    val obj = JSONObject(trimmed)
                    val out = if (indentSpaces > 0) obj.toString(indentSpaces) else obj.toString()
                    JsonToolResult(
                        formatted = out,
                        summary = "Valid JSON Object • ${obj.length()} top-level key(s)"
                    )
                }
                trimmed.startsWith("[") -> {
                    val arr = JSONArray(trimmed)
                    val out = if (indentSpaces > 0) arr.toString(indentSpaces) else arr.toString()
                    JsonToolResult(
                        formatted = out,
                        summary = "Valid JSON Array • ${arr.length()} item(s)"
                    )
                }
                else -> JsonToolResult(error = "JSON must start with '{' or '['.")
            }
        } catch (e: Exception) {
            JsonToolResult(error = "Invalid JSON: ${e.message ?: "Syntax error"}")
        }
    }

    fun computeColorContrast(red: Int, green: Int, blue: Int): ColorContrastResult {
        val r = red.coerceIn(0, 255)
        val g = green.coerceIn(0, 255)
        val b = blue.coerceIn(0, 255)
        val lum = relativeLuminance(r, g, b)
        val whiteContrast = (1.0 + 0.05) / (lum + 0.05)
        val blackContrast = (lum + 0.05) / (0.0 + 0.05)
        return ColorContrastResult(
            hex = String.format(Locale.US, "#%02X%02X%02X", r, g, b),
            rgbText = "rgb($r, $g, $b)",
            contrastOnWhite = whiteContrast,
            contrastOnBlack = blackContrast,
            whitePassesAA = whiteContrast >= 4.5,
            blackPassesAA = blackContrast >= 4.5,
            whitePassesAAA = whiteContrast >= 7.0,
            blackPassesAAA = blackContrast >= 7.0
        )
    }

    private fun relativeLuminance(r: Int, g: Int, b: Int): Double {
        fun channel(c: Int): Double {
            val s = c / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(r) + 0.7152 * channel(g) + 0.0722 * channel(b)
    }
}
