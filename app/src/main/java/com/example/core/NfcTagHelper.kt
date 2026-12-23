package com.example.core

import android.content.Context
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.nfc.tech.NdefFormatable
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

enum class NfcWriteType(val label: String) {
    URL("URL"),
    TEXT("Text"),
    WIFI("Wi-Fi")
}

data class NfcDecodedRecord(
    val typeLabel: String,
    val content: String
)

data class NfcTagSnapshot(
    val uidHex: String,
    val techList: List<String>,
    val isWritable: Boolean,
    val maxSizeBytes: Int,
    val usedSizeBytes: Int,
    val records: List<NfcDecodedRecord>
)

enum class NfcAvailability {
    SUPPORTED_ENABLED,
    SUPPORTED_DISABLED,
    NOT_SUPPORTED
}

object NfcTagHelper {

    fun checkAvailability(context: Context): NfcAvailability {
        val adapter = runCatching { NfcAdapter.getDefaultAdapter(context) }.getOrNull()
            ?: return NfcAvailability.NOT_SUPPORTED
        return if (runCatching { adapter.isEnabled }.getOrDefault(false)) {
            NfcAvailability.SUPPORTED_ENABLED
        } else {
            NfcAvailability.SUPPORTED_DISABLED
        }
    }

    fun formatUidHex(bytes: ByteArray?): String {
        if (bytes == null || bytes.isEmpty()) return "—"
        return bytes.joinToString(":") { "%02X".format(it) }
    }

    fun buildNdefMessage(
        type: NfcWriteType,
        primaryInput: String,
        wifiPassword: String = ""
    ): Result<NdefMessage> = runCatching {
        val trimmed = primaryInput.trim()
        require(trimmed.isNotEmpty()) {
            when (type) {
                NfcWriteType.URL -> "Enter a URL (e.g. https://toolcuts.app)"
                NfcWriteType.TEXT -> "Enter text to write to the tag"
                NfcWriteType.WIFI -> "Enter a Wi-Fi network name (SSID)"
            }
        }
        val record = when (type) {
            NfcWriteType.URL -> {
                val normalized = if (trimmed.contains("://")) trimmed else "https://$trimmed"
                NdefRecord.createUri(normalized)
            }
            NfcWriteType.TEXT -> NdefRecord.createTextRecord("en", trimmed)
            NfcWriteType.WIFI -> buildWifiWscRecord(trimmed, wifiPassword)
        }
        NdefMessage(arrayOf(record))
    }

    /**
     * Builds a standard Wi-Fi Alliance WSC (application/vnd.wfa.wsc) NDEF record
     * supported natively by Android to prompt joining the network on tap.
     */
    fun buildWifiWscRecord(ssid: String, password: String): NdefRecord {
        val payload = buildWifiWscPayload(ssid, password)
        return NdefRecord.createMime("application/vnd.wfa.wsc", payload)
    }

    fun buildWifiWscPayload(ssid: String, password: String): ByteArray {
        val ssidBytes = ssid.toByteArray(StandardCharsets.UTF_8)
        val passBytes = password.toByteArray(StandardCharsets.UTF_8)
        val authType = if (password.isEmpty()) 0x0001 else 0x0020 // Open vs WPA2-Personal
        val encType = if (password.isEmpty()) 0x0001 else 0x0008  // None vs AES

        val cred = ByteArrayOutputStream().apply {
            // Network Index = 1
            write(byteArrayOf(0x10, 0x26, 0x00, 0x01, 0x01))
            // SSID
            writeShort(0x1045)
            writeShort(ssidBytes.size)
            write(ssidBytes)
            // Authentication Type
            writeShort(0x1003)
            writeShort(2)
            writeShort(authType)
            // Encryption Type
            writeShort(0x100F)
            writeShort(2)
            writeShort(encType)
            // Network Key
            if (passBytes.isNotEmpty()) {
                writeShort(0x1027)
                writeShort(passBytes.size)
                write(passBytes)
            }
            // MAC Address (broadcast)
            write(byteArrayOf(0x10, 0x20, 0x00, 0x06, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte()))
        }.toByteArray()

        return ByteArrayOutputStream().apply {
            // Credential TLV container
            writeShort(0x100E)
            writeShort(cred.size)
            write(cred)
        }.toByteArray()
    }

    private fun ByteArrayOutputStream.writeShort(value: Int) {
        write((value shr 8) and 0xFF)
        write(value and 0xFF)
    }

    fun readTag(tag: Tag): NfcTagSnapshot {
        val techList = tag.techList.map { it.substringAfterLast('.') }
        val ndef = Ndef.get(tag)
        if (ndef == null) {
            return NfcTagSnapshot(
                uidHex = formatUidHex(tag.id),
                techList = techList,
                isWritable = NdefFormatable.get(tag) != null,
                maxSizeBytes = 0,
                usedSizeBytes = 0,
                records = emptyList()
            )
        }
        return try {
            ndef.connect()
            val message = ndef.ndefMessage ?: ndef.cachedNdefMessage
            val records = message?.records?.map(::decodeRecord).orEmpty()
            val usedBytes = message?.toByteArray()?.size ?: 0
            NfcTagSnapshot(
                uidHex = formatUidHex(tag.id),
                techList = techList,
                isWritable = ndef.isWritable,
                maxSizeBytes = ndef.maxSize,
                usedSizeBytes = usedBytes,
                records = records
            )
        } catch (_: Exception) {
            NfcTagSnapshot(
                uidHex = formatUidHex(tag.id),
                techList = techList,
                isWritable = ndef.isWritable,
                maxSizeBytes = ndef.maxSize,
                usedSizeBytes = 0,
                records = emptyList()
            )
        } finally {
            runCatching { ndef.close() }
        }
    }

    fun writeMessage(tag: Tag, message: NdefMessage): Result<Int> = runCatching {
        val size = message.toByteArray().size
        val ndef = Ndef.get(tag)
        if (ndef != null) {
            ndef.connect()
            try {
                require(ndef.isWritable) { "This NFC tag is read-only." }
                require(size <= ndef.maxSize) { "Payload ($size B) exceeds tag capacity (${ndef.maxSize} B)." }
                ndef.writeNdefMessage(message)
            } finally {
                runCatching { ndef.close() }
            }
            size
        } else {
            val formattable = NdefFormatable.get(tag) ?: error("Tag does not support NDEF.")
            formattable.connect()
            try {
                formattable.format(message)
            } finally {
                runCatching { formattable.close() }
            }
            size
        }
    }

    private fun decodeRecord(record: NdefRecord): NfcDecodedRecord {
        return when {
            record.tnf == NdefRecord.TNF_WELL_KNOWN && record.type.contentEquals(NdefRecord.RTD_TEXT) -> {
                val payload = record.payload
                if (payload.isEmpty()) return NfcDecodedRecord("Text", "")
                val langLen = payload[0].toInt() and 0x3F
                val isUtf16 = (payload[0].toInt() and 0x80) != 0
                val charset = if (isUtf16) StandardCharsets.UTF_16 else StandardCharsets.UTF_8
                val text = if (1 + langLen <= payload.size) {
                    String(payload, 1 + langLen, payload.size - 1 - langLen, charset)
                } else {
                    ""
                }
                NfcDecodedRecord("Text", text)
            }
            record.tnf == NdefRecord.TNF_WELL_KNOWN && record.type.contentEquals(NdefRecord.RTD_URI) -> {
                val uri = runCatching { record.toUri()?.toString() }.getOrNull()
                NfcDecodedRecord("URI", uri ?: String(record.payload, StandardCharsets.UTF_8))
            }
            record.tnf == NdefRecord.TNF_MIME_MEDIA -> {
                val mime = String(record.type, StandardCharsets.US_ASCII)
                val preview = if (mime == "application/vnd.wfa.wsc") {
                    "Wi-Fi Network Configuration (${record.payload.size} B)"
                } else {
                    String(record.payload, StandardCharsets.UTF_8).take(140)
                }
                NfcDecodedRecord(mime, preview)
            }
            else -> {
                NfcDecodedRecord(
                    typeLabel = "Raw (TNF ${record.tnf})",
                    content = String(record.payload, StandardCharsets.UTF_8).take(140)
                )
            }
        }
    }
}
