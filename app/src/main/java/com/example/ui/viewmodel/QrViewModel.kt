package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.QrGenerator
import com.example.core.ToolCutsContainer
import com.example.core.await
import com.example.data.local.QrHistoryEntity
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class QrTabMode { SCANNER, GENERATOR }

data class ScannedQrResult(
    val rawValue: String,
    val formatLabel: String,
    val valueTypeLabel: String,
    val isUrl: Boolean,
    val wifiSsid: String? = null,
    val wifiPassword: String? = null
)

data class QrUiState(
    val mode: QrTabMode = QrTabMode.SCANNER,
    val isScanningPaused: Boolean = false,
    val torchEnabled: Boolean = false,
    val lastScanned: ScannedQrResult? = null,
    val galleryError: String? = null,
    val generatorText: String = "https://toolcuts.raft",
    val wifiSsidInput: String = "",
    val wifiPassInput: String = "",
    val useWifiTemplate: Boolean = false,
    val generatedBitmap: Bitmap? = null,
    val sharedQrUri: Uri? = null
)

class QrViewModel(application: Application) : AndroidViewModel(application) {
    private val container = ToolCutsContainer.get(application)
    private val repository = container.repository
    private var scannerInitialized = false
    private val scanner by lazy {
        scannerInitialized = true
        BarcodeScanning.getClient()
    }

    private val _uiState = MutableStateFlow(QrUiState())
    val uiState: StateFlow<QrUiState> = _uiState.asStateFlow()

    val history: StateFlow<List<QrHistoryEntity>> = repository.qrHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var qrGenJob: Job? = null

    init {
        regenerateQr()
    }

    fun setMode(mode: QrTabMode) {
        _uiState.value = _uiState.value.copy(mode = mode)
    }

    fun toggleTorch() {
        _uiState.value = _uiState.value.copy(torchEnabled = !_uiState.value.torchEnabled)
    }

    fun setScanningPaused(paused: Boolean) {
        _uiState.value = _uiState.value.copy(isScanningPaused = paused)
    }

    fun onBarcodeDetected(barcodes: List<Barcode>) {
        if (_uiState.value.isScanningPaused) return
        val first = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() } ?: return
        val raw = first.rawValue ?: return
        if (_uiState.value.lastScanned?.rawValue == raw) return

        val parsed = toScannedResult(first)
        _uiState.value = _uiState.value.copy(
            lastScanned = parsed,
            isScanningPaused = true,
            galleryError = null
        )
        viewModelScope.launch {
            repository.addQrRecord(raw, parsed.formatLabel, isGenerated = false)
        }
    }

    fun scanGalleryImage(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val image = InputImage.fromFilePath(getApplication(), uri)
                val barcodes = scanner.process(image).await()
                val first = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }
                if (first != null) {
                    val parsed = toScannedResult(first)
                    _uiState.value = _uiState.value.copy(
                        lastScanned = parsed,
                        isScanningPaused = true,
                        galleryError = null
                    )
                    repository.addQrRecord(parsed.rawValue, parsed.formatLabel, isGenerated = false)
                } else {
                    _uiState.value = _uiState.value.copy(
                        galleryError = "No QR code or barcode detected in that image."
                    )
                }
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    galleryError = err.localizedMessage ?: "Failed to read image"
                )
            }
        }
    }

    fun resumeScanning() {
        _uiState.value = _uiState.value.copy(
            isScanningPaused = false,
            lastScanned = null,
            galleryError = null
        )
    }

    fun updateGeneratorText(text: String) {
        _uiState.value = _uiState.value.copy(generatorText = text)
        regenerateQr()
    }

    fun setWifiTemplateMode(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(useWifiTemplate = enabled)
        regenerateQr()
    }

    fun updateWifiCredentials(ssid: String, password: String) {
        _uiState.value = _uiState.value.copy(wifiSsidInput = ssid, wifiPassInput = password)
        regenerateQr()
    }

    fun saveGeneratedToHistory() {
        val payload = currentGeneratorPayload()
        if (payload.isBlank()) return
        viewModelScope.launch {
            repository.addQrRecord(
                content = payload,
                formatLabel = if (_uiState.value.useWifiTemplate) "Wi-Fi QR" else "QR Code",
                isGenerated = true
            )
        }
    }

    fun exportGeneratedQr(onReady: (Uri) -> Unit) {
        val bmp = _uiState.value.generatedBitmap ?: return
        viewModelScope.launch {
            val uri = QrGenerator.saveQrBitmapToCacheUri(getApplication(), bmp)
            if (uri != null) {
                _uiState.value = _uiState.value.copy(sharedQrUri = uri)
                onReady(uri)
            }
        }
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch { repository.deleteQrRecord(id) }
    }

    fun clearHistory() {
        viewModelScope.launch { repository.clearQrHistory() }
    }

    private fun escapeWifiField(value: String): String = buildString(value.length) {
        for (ch in value) {
            if (ch == '\\' || ch == ';' || ch == ',' || ch == ':' || ch == '"') {
                append('\\')
            }
            append(ch)
        }
    }

    private fun currentGeneratorPayload(): String {
        val st = _uiState.value
        return if (st.useWifiTemplate) {
            val ssid = st.wifiSsidInput.trim()
            if (ssid.isEmpty()) {
                ""
            } else {
                val escapedSsid = escapeWifiField(ssid)
                if (st.wifiPassInput.isEmpty()) {
                    "WIFI:T:nopass;S:$escapedSsid;;"
                } else {
                    "WIFI:T:WPA;S:$escapedSsid;P:${escapeWifiField(st.wifiPassInput)};;"
                }
            }
        } else {
            st.generatorText
        }
    }

    private fun regenerateQr() {
        val payload = currentGeneratorPayload()
        qrGenJob?.cancel()
        qrGenJob = viewModelScope.launch {
            val bmp = QrGenerator.generateQrBitmap(payload, sizePx = 640)
            _uiState.value = _uiState.value.copy(generatedBitmap = bmp)
        }
    }

    private fun toScannedResult(barcode: Barcode): ScannedQrResult {
        val raw = barcode.rawValue.orEmpty()
        val formatLabel = when (barcode.format) {
            Barcode.FORMAT_QR_CODE -> "QR Code"
            Barcode.FORMAT_EAN_13 -> "EAN-13"
            Barcode.FORMAT_EAN_8 -> "EAN-8"
            Barcode.FORMAT_UPC_A -> "UPC-A"
            Barcode.FORMAT_CODE_128 -> "Code 128"
            Barcode.FORMAT_PDF417 -> "PDF417"
            Barcode.FORMAT_AZTEC -> "Aztec"
            else -> "Barcode"
        }
        val typeLabel = when (barcode.valueType) {
            Barcode.TYPE_URL -> "Web Link"
            Barcode.TYPE_WIFI -> "Wi-Fi Network"
            Barcode.TYPE_EMAIL -> "Email"
            Barcode.TYPE_PHONE -> "Phone Number"
            Barcode.TYPE_CONTACT_INFO -> "Contact Card"
            else -> "Text"
        }
        val isUrl = barcode.valueType == Barcode.TYPE_URL ||
            raw.startsWith("http://", ignoreCase = true) ||
            raw.startsWith("https://", ignoreCase = true)
        return ScannedQrResult(
            rawValue = raw,
            formatLabel = formatLabel,
            valueTypeLabel = typeLabel,
            isUrl = isUrl,
            wifiSsid = barcode.wifi?.ssid,
            wifiPassword = barcode.wifi?.password
        )
    }

    override fun onCleared() {
        super.onCleared()
        if (scannerInitialized) {
            runCatching { scanner.close() }
        }
    }
}
