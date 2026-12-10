package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.CompressedImageResult
import com.example.core.DnsInspectResult
import com.example.core.ExportedPdfResult
import com.example.core.FileHashResult
import com.example.core.LanHostEntry
import com.example.core.NetworkDiagnosticEngine
import com.example.core.NetworkDiagnosticReport
import com.example.core.NetworkExplainerItem
import com.example.core.NetworkLanTools
import com.example.core.NetworkSnapshot
import com.example.core.NetworkUtils
import com.example.core.PdfAndImageUtils
import com.example.core.PingResult
import com.example.core.SecurityToolsUtils
import com.example.core.SpeedTestEngine
import com.example.core.SpeedTestPhase
import com.example.core.SpeedTestProgress
import com.example.core.SpeedTestRecord
import com.example.core.await
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ToolsLabUiState(
    // OCR & Document PDF
    val ocrText: String = "",
    val isOcrRunning: Boolean = false,
    val ocrError: String? = null,
    val exportedPdf: ExportedPdfResult? = null,
    // Image Compressor & Multi-Image PDF
    val selectedImagesForToolkit: List<Uri> = emptyList(),
    val compressQuality: Int = 78,
    val compressMaxDim: Int = 1600,
    val isMediaToolkitBusy: Boolean = false,
    val compressedImage: CompressedImageResult? = null,
    val mergedPdf: ExportedPdfResult? = null,
    val mediaToolkitError: String? = null,
    // LAN Scanner, WoL & Ping
    val networkSnapshot: NetworkSnapshot = NetworkSnapshot(),
    val isScanningLan: Boolean = false,
    val lanScanProgress: Int = 0,
    val lanHosts: List<LanHostEntry> = emptyList(),
    val wolMacInput: String = "",
    val wolBroadcastInput: String = "255.255.255.255",
    val wolStatus: String? = null,
    val pingHostInput: String = "1.1.1.1",
    val pingPortInput: String = "",
    val isPinging: Boolean = false,
    val pingHistory: List<PingResult> = emptyList(),
    // Password & File Checksum
    val passwordLength: Int = 16,
    val useUpper: Boolean = true,
    val useLower: Boolean = true,
    val useDigits: Boolean = true,
    val useSymbols: Boolean = true,
    val generatedPassword: String = "",
    val passwordEntropyBits: Int = 0,
    val isHashingFile: Boolean = false,
    val fileHashResult: FileHashResult? = null,
    val expectedHashInput: String = "",
    val hashError: String? = null,
    // Internet Speed Test
    val speedTest: SpeedTestProgress = SpeedTestProgress(),
    val speedTestHistory: List<SpeedTestRecord> = emptyList(),
    val speedTestDoomTrigger: Int = 0,
    // Network Diagnostic & Explanation Tool
    val isRunningDiagnostics: Boolean = false,
    val diagnosticReport: NetworkDiagnosticReport? = null,
    val dnsInspectInput: String = "cloudflare.com",
    val isInspectingDns: Boolean = false,
    val dnsInspectResult: DnsInspectResult? = null,
    val explainerQuery: String = "",
    val explainerCategory: String = "All",
    val explainerItems: List<NetworkExplainerItem> = NetworkDiagnosticEngine.knowledgeBase
)

class ToolsLabViewModel(application: Application) : AndroidViewModel(application) {

    private val textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    private val _uiState = MutableStateFlow(
        ToolsLabUiState(networkSnapshot = NetworkUtils.getNetworkSnapshot(application))
    )
    val uiState: StateFlow<ToolsLabUiState> = _uiState.asStateFlow()

    private var speedTestJob: Job? = null

    init {
        regeneratePassword()
    }

    fun runOcrOnImage(uri: Uri) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isOcrRunning = true, ocrError = null, exportedPdf = null)
            runCatching {
                val input = InputImage.fromFilePath(getApplication(), uri)
                val result = textRecognizer.process(input).await()
                result.text.trim()
            }.onSuccess { text ->
                _uiState.value = _uiState.value.copy(
                    isOcrRunning = false,
                    ocrText = text,
                    ocrError = if (text.isBlank()) "No readable text found in that image." else null
                )
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isOcrRunning = false,
                    ocrError = err.localizedMessage ?: "OCR failed"
                )
            }
        }
    }

    fun updateOcrText(text: String) {
        _uiState.value = _uiState.value.copy(ocrText = text)
    }

    fun exportOcrAsPdf(onReady: (ExportedPdfResult) -> Unit) {
        val text = _uiState.value.ocrText
        if (text.isBlank()) return
        viewModelScope.launch {
            PdfAndImageUtils.exportTextToPdf(getApplication(), "ToolCuts Document Scan", text)
                .onSuccess { res ->
                    _uiState.value = _uiState.value.copy(exportedPdf = res)
                    onReady(res)
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(ocrError = err.localizedMessage)
                }
        }
    }

    fun setToolkitImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        _uiState.value = _uiState.value.copy(
            selectedImagesForToolkit = uris,
            compressedImage = null,
            mergedPdf = null,
            mediaToolkitError = null
        )
    }

    fun updateCompressSettings(quality: Int, maxDim: Int) {
        _uiState.value = _uiState.value.copy(compressQuality = quality, compressMaxDim = maxDim)
    }

    fun compressFirstSelectedImage() {
        val first = _uiState.value.selectedImagesForToolkit.firstOrNull() ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isMediaToolkitBusy = true, mediaToolkitError = null)
            PdfAndImageUtils.compressImage(
                getApplication(),
                first,
                _uiState.value.compressQuality,
                _uiState.value.compressMaxDim
            ).onSuccess { res ->
                _uiState.value = _uiState.value.copy(isMediaToolkitBusy = false, compressedImage = res)
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(isMediaToolkitBusy = false, mediaToolkitError = err.localizedMessage)
            }
        }
    }

    fun mergeSelectedImagesToPdf() {
        val uris = _uiState.value.selectedImagesForToolkit
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isMediaToolkitBusy = true, mediaToolkitError = null)
            PdfAndImageUtils.mergeImagesToPdf(getApplication(), uris)
                .onSuccess { res ->
                    _uiState.value = _uiState.value.copy(isMediaToolkitBusy = false, mergedPdf = res)
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(isMediaToolkitBusy = false, mediaToolkitError = err.localizedMessage)
                }
        }
    }

    fun refreshNetwork() {
        _uiState.value = _uiState.value.copy(
            networkSnapshot = NetworkUtils.getNetworkSnapshot(getApplication())
        )
    }

    fun scanLanSubnet() {
        refreshNetwork()
        val ip = _uiState.value.networkSnapshot.localIp
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isScanningLan = true, lanScanProgress = 0, lanHosts = emptyList())
            val hosts = NetworkLanTools.scanSubnet(ip) { done ->
                _uiState.value = _uiState.value.copy(lanScanProgress = done)
            }
            _uiState.value = _uiState.value.copy(isScanningLan = false, lanHosts = hosts)
        }
    }

    fun updateWolInputs(mac: String, broadcast: String) {
        _uiState.value = _uiState.value.copy(wolMacInput = mac, wolBroadcastInput = broadcast, wolStatus = null)
    }

    fun sendWakeOnLan() {
        val st = _uiState.value
        viewModelScope.launch {
            NetworkLanTools.sendWakeOnLan(st.wolMacInput, st.wolBroadcastInput)
                .onSuccess { msg -> _uiState.value = _uiState.value.copy(wolStatus = msg) }
                .onFailure { err -> _uiState.value = _uiState.value.copy(wolStatus = err.localizedMessage) }
        }
    }

    fun updatePingInputs(host: String, port: String) {
        _uiState.value = _uiState.value.copy(pingHostInput = host, pingPortInput = port)
    }

    fun runPingProbe() {
        val host = _uiState.value.pingHostInput.trim()
        val port = _uiState.value.pingPortInput.trim().toIntOrNull()
        if (host.isEmpty()) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isPinging = true)
            val result = NetworkUtils.probeHost(host, port)
            _uiState.value = _uiState.value.copy(
                isPinging = false,
                pingHistory = (listOf(result) + _uiState.value.pingHistory).take(8)
            )
        }
    }

    fun updatePasswordOptions(
        length: Int = _uiState.value.passwordLength,
        upper: Boolean = _uiState.value.useUpper,
        lower: Boolean = _uiState.value.useLower,
        digits: Boolean = _uiState.value.useDigits,
        symbols: Boolean = _uiState.value.useSymbols
    ) {
        _uiState.value = _uiState.value.copy(
            passwordLength = length,
            useUpper = upper,
            useLower = lower,
            useDigits = digits,
            useSymbols = symbols
        )
        regeneratePassword()
    }

    fun regeneratePassword() {
        val st = _uiState.value
        val res = SecurityToolsUtils.generatePassword(
            length = st.passwordLength,
            includeUpper = st.useUpper,
            includeLower = st.useLower,
            includeDigits = st.useDigits,
            includeSymbols = st.useSymbols
        )
        _uiState.value = st.copy(
            generatedPassword = res.password,
            passwordEntropyBits = res.entropyBits
        )
    }

    fun computeFileChecksum(uri: Uri) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isHashingFile = true, hashError = null)
            SecurityToolsUtils.computeFileHashes(getApplication(), uri)
                .onSuccess { res ->
                    _uiState.value = _uiState.value.copy(isHashingFile = false, fileHashResult = res)
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(isHashingFile = false, hashError = err.localizedMessage)
                }
        }
    }

    fun updateExpectedHash(hash: String) {
        _uiState.value = _uiState.value.copy(expectedHashInput = hash)
    }

    fun startSpeedTest() {
        speedTestJob?.cancel()
        refreshNetwork()
        _uiState.value = _uiState.value.copy(
            speedTestDoomTrigger = _uiState.value.speedTestDoomTrigger + 1
        )
        val transport = _uiState.value.networkSnapshot.transportLabel
        speedTestJob = viewModelScope.launch {
            SpeedTestEngine.runTest().collect { progress ->
                _uiState.value = _uiState.value.copy(speedTest = progress)
                if (progress.phase == SpeedTestPhase.COMPLETE) {
                    val record = SpeedTestRecord(
                        transportLabel = transport,
                        pingMs = progress.pingMs,
                        jitterMs = progress.jitterMs,
                        downloadMbps = progress.downloadMbps,
                        uploadMbps = progress.uploadMbps
                    )
                    _uiState.value = _uiState.value.copy(
                        speedTestHistory = (listOf(record) + _uiState.value.speedTestHistory).take(6)
                    )
                }
            }
        }
    }

    fun stopSpeedTest() {
        speedTestJob?.cancel()
        speedTestJob = null
        _uiState.value = _uiState.value.copy(
            speedTest = SpeedTestProgress(phase = SpeedTestPhase.IDLE)
        )
    }

    fun runFullDiagnostics() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isRunningDiagnostics = true)
            val report = NetworkDiagnosticEngine.runFullDiagnostics(getApplication())
            _uiState.value = _uiState.value.copy(
                isRunningDiagnostics = false,
                diagnosticReport = report
            )
            refreshNetwork()
        }
    }

    fun updateDnsInspectInput(host: String) {
        _uiState.value = _uiState.value.copy(dnsInspectInput = host)
    }

    fun runDnsAndHttpInspect() {
        val target = _uiState.value.dnsInspectInput.trim()
        if (target.isEmpty()) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isInspectingDns = true)
            val res = NetworkDiagnosticEngine.inspectDomainAndHttp(target)
            _uiState.value = _uiState.value.copy(
                isInspectingDns = false,
                dnsInspectResult = res
            )
        }
    }

    fun updateExplainerFilter(
        query: String = _uiState.value.explainerQuery,
        category: String = _uiState.value.explainerCategory
    ) {
        val filtered = NetworkDiagnosticEngine.knowledgeBase.filter { item ->
            val catOk = category == "All" || item.category.equals(category, ignoreCase = true)
            val qOk = query.isBlank() ||
                item.title.contains(query, ignoreCase = true) ||
                item.summary.contains(query, ignoreCase = true) ||
                item.troubleshooting.contains(query, ignoreCase = true)
            catOk && qOk
        }
        _uiState.value = _uiState.value.copy(
            explainerQuery = query,
            explainerCategory = category,
            explainerItems = filtered
        )
    }

    fun probeExplainerPort(port: Int) {
        _uiState.value = _uiState.value.copy(
            pingHostInput = "1.1.1.1",
            pingPortInput = port.toString()
        )
        runPingProbe()
    }

    override fun onCleared() {
        super.onCleared()
        speedTestJob?.cancel()
        runCatching { textRecognizer.close() }
    }
}
