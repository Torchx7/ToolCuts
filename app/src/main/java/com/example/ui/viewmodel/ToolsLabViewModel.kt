package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import android.nfc.Tag
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.ColorContrastResult
import com.example.core.CompressedImageResult
import com.example.core.DevAndDeviceUtils
import com.example.core.DeviceHealthSnapshot
import com.example.core.DnsInspectResult
import com.example.core.ExifInspectionResult
import com.example.core.ExifMetadataUtils
import com.example.core.ExifStripResult
import com.example.core.ExportedHtmlResult
import com.example.core.ExportedPdfResult
import com.example.core.FileHashResult
import com.example.core.JsonToolResult
import com.example.core.LanHostEntry
import com.example.core.NetworkDiagnosticEngine
import com.example.core.NetworkDiagnosticReport
import com.example.core.NetworkExplainerItem
import com.example.core.NetworkLanTools
import com.example.core.NetworkSnapshot
import com.example.core.NetworkUtils
import com.example.core.NfcAvailability
import com.example.core.NfcTagHelper
import com.example.core.NfcTagSnapshot
import com.example.core.NfcWriteType
import com.example.core.PdfAndImageUtils
import com.example.core.PingResult
import com.example.core.ProToolsUtils
import com.example.core.RegexPreset
import com.example.core.RegexTestResult
import com.example.core.SecurityToolsUtils
import com.example.core.SpeedTestEngine
import com.example.core.SpeedTestPhase
import com.example.core.SpeedTestProgress
import com.example.core.SpeedTestRecord
import com.example.core.SpeedTestServer
import com.example.core.SubnetInfo
import com.example.core.WifiAnalysisReport
import com.example.core.WifiAnalyzerEngine
import com.example.core.await
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
    val selectedSpeedServer: SpeedTestServer = SpeedTestServer.AUTO,
    val quickSpeedTestMode: Boolean = false,
    // Network Diagnostic & Explanation Tool
    val isRunningDiagnostics: Boolean = false,
    val diagnosticReport: NetworkDiagnosticReport? = null,
    val dnsInspectInput: String = "cloudflare.com",
    val isInspectingDns: Boolean = false,
    val dnsInspectResult: DnsInspectResult? = null,
    val explainerQuery: String = "",
    val explainerCategory: String = "All",
    val explainerItems: List<NetworkExplainerItem> = NetworkDiagnosticEngine.knowledgeBase,
    // Device & Developer Utilities
    val deviceSnapshot: DeviceHealthSnapshot? = null,
    val subnetInput: String = "192.168.1.10/24",
    val subnetResult: SubnetInfo? = null,
    val subnetError: String? = null,
    val codecInput: String = "",
    val codecOutput: String = "",
    val codecError: String? = null,
    val jsonInput: String = "{\"app\":\"ToolCuts Raft\",\"version\":\"1.6\",\"tools\":49}",
    val jsonResult: JsonToolResult = JsonToolResult(),
    val colorR: Int = 225,
    val colorG: Int = 29,
    val colorB: Int = 72,
    val colorHexInput: String = "#E11D48",
    val colorResult: ColorContrastResult = DevAndDeviceUtils.computeColorContrast(225, 29, 72),
    // Wi-Fi Channel & Signal Analyzer
    val wifiReport: WifiAnalysisReport = WifiAnalysisReport(),
    val wifiRssiHistory: List<Int> = emptyList(),
    val isWifiMonitoring: Boolean = false,
    // EXIF Metadata Viewer & Stripper
    val exifInspecting: Boolean = false,
    val exifStripping: Boolean = false,
    val exifResult: ExifInspectionResult? = null,
    val exifStripResult: ExifStripResult? = null,
    val exifError: String? = null,
    // Regex Tester
    val regexPattern: String = """[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""",
    val regexSampleText: String = "Reach support@toolcuts.app or admin@example.org for help.",
    val regexIgnoreCase: Boolean = false,
    val regexMultiline: Boolean = true,
    val regexDotAll: Boolean = false,
    val regexResult: RegexTestResult = RegexTestResult(),
    // Markdown Editor & Live Preview
    val markdownInput: String = "# ToolCuts Note\n\nWrite **bold**, *italic*, `code`, or a [link](https://toolcuts.app).\n\n- Fast local preview\n- Safe HTML & PDF export\n\n> Built for offline work\n\n```kotlin\nprintln(\"Hello Raft\")\n```",
    val markdownExportStatus: String? = null,
    val markdownHtmlExport: ExportedHtmlResult? = null,
    val markdownPdfExport: ExportedPdfResult? = null,
    // NFC Tag Reader & Writer
    val nfcAvailability: NfcAvailability = NfcAvailability.NOT_SUPPORTED,
    val nfcWriteArmed: Boolean = false,
    val nfcWriteType: NfcWriteType = NfcWriteType.URL,
    val nfcWritePrimary: String = "https://toolcuts.app",
    val nfcWriteWifiPassword: String = "",
    val nfcLastTag: NfcTagSnapshot? = null,
    val nfcStatusMessage: String? = null
)

class ToolsLabViewModel(application: Application) : AndroidViewModel(application) {

    private var textRecognizerInitialized = false
    private val textRecognizer by lazy {
        textRecognizerInitialized = true
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private val _uiState = MutableStateFlow(
        ToolsLabUiState(networkSnapshot = NetworkUtils.getNetworkSnapshot(application))
    )
    val uiState: StateFlow<ToolsLabUiState> = _uiState.asStateFlow()

    private var speedTestJob: Job? = null
    private var wifiMonitorJob: Job? = null

    init {
        regeneratePassword()
        val localIp = _uiState.value.networkSnapshot.localIp
        val initialCidr = if (localIp != "127.0.0.1" && localIp.count { it == '.' } == 3) {
            "$localIp/24"
        } else {
            "192.168.1.10/24"
        }
        val initialRegex = ProToolsUtils.evaluateRegex(
            patternText = _uiState.value.regexPattern,
            sampleText = _uiState.value.regexSampleText,
            ignoreCase = _uiState.value.regexIgnoreCase,
            multiline = _uiState.value.regexMultiline,
            dotAll = _uiState.value.regexDotAll
        )
        _uiState.value = _uiState.value.copy(
            subnetInput = initialCidr,
            subnetResult = DevAndDeviceUtils.calculateSubnet(initialCidr).getOrNull(),
            deviceSnapshot = DevAndDeviceUtils.readDeviceSnapshot(application),
            jsonResult = DevAndDeviceUtils.formatJson(_uiState.value.jsonInput),
            regexResult = initialRegex,
            nfcAvailability = NfcTagHelper.checkAvailability(application)
        )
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

    fun setSpeedServer(server: SpeedTestServer) {
        _uiState.value = _uiState.value.copy(selectedSpeedServer = server)
    }

    fun toggleQuickSpeedMode() {
        _uiState.value = _uiState.value.copy(quickSpeedTestMode = !_uiState.value.quickSpeedTestMode)
    }

    fun clearSpeedTestHistory() {
        _uiState.value = _uiState.value.copy(speedTestHistory = emptyList())
    }

    fun startSpeedTest() {
        speedTestJob?.cancel()
        refreshNetwork()
        val server = _uiState.value.selectedSpeedServer
        val quick = _uiState.value.quickSpeedTestMode
        _uiState.value = _uiState.value.copy(
            speedTestDoomTrigger = _uiState.value.speedTestDoomTrigger + 1
        )
        val transport = _uiState.value.networkSnapshot.transportLabel
        speedTestJob = viewModelScope.launch {
            SpeedTestEngine.runTest(preferredServer = server, quickMode = quick).collect { progress ->
                _uiState.value = _uiState.value.copy(speedTest = progress)
                if (progress.phase == SpeedTestPhase.COMPLETE) {
                    val record = SpeedTestRecord(
                        transportLabel = transport,
                        serverLabel = progress.serverLabel.substringBefore(" ("),
                        pingMs = progress.pingMs,
                        jitterMs = progress.jitterMs,
                        downloadMbps = progress.downloadMbps,
                        uploadMbps = progress.uploadMbps
                    )
                    _uiState.value = _uiState.value.copy(
                        speedTestHistory = (listOf(record) + _uiState.value.speedTestHistory).take(8)
                    )
                }
            }
        }
    }

    fun stopSpeedTest() {
        speedTestJob?.cancel()
        speedTestJob = null
        _uiState.value = _uiState.value.copy(
            speedTest = SpeedTestProgress(
                phase = SpeedTestPhase.IDLE,
                serverLabel = _uiState.value.selectedSpeedServer.label
            )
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

    fun refreshDeviceSnapshot() {
        _uiState.value = _uiState.value.copy(
            deviceSnapshot = DevAndDeviceUtils.readDeviceSnapshot(getApplication())
        )
    }

    fun updateSubnetInput(input: String) {
        _uiState.value = _uiState.value.copy(subnetInput = input, subnetError = null)
    }

    fun calculateSubnet() {
        DevAndDeviceUtils.calculateSubnet(_uiState.value.subnetInput)
            .onSuccess { info ->
                _uiState.value = _uiState.value.copy(subnetResult = info, subnetError = null)
            }
            .onFailure { err ->
                _uiState.value = _uiState.value.copy(subnetResult = null, subnetError = err.localizedMessage)
            }
    }

    fun updateCodecInput(input: String) {
        _uiState.value = _uiState.value.copy(codecInput = input, codecError = null)
    }

    fun runBase64Encode() {
        val out = DevAndDeviceUtils.encodeBase64(_uiState.value.codecInput)
        _uiState.value = _uiState.value.copy(codecOutput = out, codecError = null)
    }

    fun runBase64Decode() {
        DevAndDeviceUtils.decodeBase64(_uiState.value.codecInput)
            .onSuccess { out -> _uiState.value = _uiState.value.copy(codecOutput = out, codecError = null) }
            .onFailure { _uiState.value = _uiState.value.copy(codecOutput = "", codecError = "Invalid Base64 text.") }
    }

    fun runUrlEncode() {
        val out = DevAndDeviceUtils.encodeUrl(_uiState.value.codecInput)
        _uiState.value = _uiState.value.copy(codecOutput = out, codecError = null)
    }

    fun runUrlDecode() {
        DevAndDeviceUtils.decodeUrl(_uiState.value.codecInput)
            .onSuccess { out -> _uiState.value = _uiState.value.copy(codecOutput = out, codecError = null) }
            .onFailure { _uiState.value = _uiState.value.copy(codecOutput = "", codecError = "Invalid URL-encoded text.") }
    }

    fun swapCodecOutput() {
        val out = _uiState.value.codecOutput
        if (out.isNotEmpty()) {
            _uiState.value = _uiState.value.copy(codecInput = out, codecOutput = "", codecError = null)
        }
    }

    fun updateJsonInput(input: String) {
        _uiState.value = _uiState.value.copy(jsonInput = input)
    }

    fun formatJsonPretty() {
        _uiState.value = _uiState.value.copy(
            jsonResult = DevAndDeviceUtils.formatJson(_uiState.value.jsonInput, indentSpaces = 2)
        )
    }

    fun minifyJson() {
        _uiState.value = _uiState.value.copy(
            jsonResult = DevAndDeviceUtils.formatJson(_uiState.value.jsonInput, indentSpaces = 0)
        )
    }

    fun updateColorRgb(r: Int, g: Int, b: Int) {
        val res = DevAndDeviceUtils.computeColorContrast(r, g, b)
        _uiState.value = _uiState.value.copy(
            colorR = r.coerceIn(0, 255),
            colorG = g.coerceIn(0, 255),
            colorB = b.coerceIn(0, 255),
            colorHexInput = res.hex,
            colorResult = res
        )
    }

    fun updateColorHexInput(raw: String) {
        _uiState.value = _uiState.value.copy(colorHexInput = raw)
        val clean = raw.trim().removePrefix("#")
        if (clean.length == 6) {
            val parsed = clean.toLongOrNull(16) ?: return
            val r = ((parsed shr 16) and 0xFF).toInt()
            val g = ((parsed shr 8) and 0xFF).toInt()
            val b = (parsed and 0xFF).toInt()
            val res = DevAndDeviceUtils.computeColorContrast(r, g, b)
            _uiState.value = _uiState.value.copy(colorR = r, colorG = g, colorB = b, colorResult = res)
        }
    }

    // --- Wi-Fi Channel & Signal Analyzer ---

    fun scanWifiChannels(triggerScan: Boolean = true) {
        viewModelScope.launch(Dispatchers.IO) {
            val report = WifiAnalyzerEngine.inspect(getApplication(), triggerScan = triggerScan)
            val prev = _uiState.value.wifiRssiHistory
            val updated = if (report.connectedRssiDbm in -119..-1) {
                (prev + report.connectedRssiDbm).takeLast(30)
            } else {
                prev
            }
            _uiState.value = _uiState.value.copy(
                wifiReport = report,
                wifiRssiHistory = updated
            )
        }
    }

    fun startWifiMonitoring() {
        if (wifiMonitorJob?.isActive == true) return
        _uiState.value = _uiState.value.copy(isWifiMonitoring = true)
        wifiMonitorJob = viewModelScope.launch(Dispatchers.IO) {
            var tick = 0
            while (true) {
                val report = WifiAnalyzerEngine.inspect(getApplication(), triggerScan = tick % 5 == 0)
                val prev = _uiState.value.wifiRssiHistory
                val updated = if (report.connectedRssiDbm in -119..-1) {
                    (prev + report.connectedRssiDbm).takeLast(30)
                } else {
                    prev
                }
                _uiState.value = _uiState.value.copy(
                    wifiReport = report,
                    wifiRssiHistory = updated
                )
                tick++
                delay(1600L)
            }
        }
    }

    fun stopWifiMonitoring() {
        wifiMonitorJob?.cancel()
        wifiMonitorJob = null
        _uiState.value = _uiState.value.copy(isWifiMonitoring = false)
    }

    // --- EXIF Metadata Viewer & Stripper ---

    fun inspectExifImage(uri: Uri) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                exifInspecting = true,
                exifError = null,
                exifStripResult = null
            )
            ExifMetadataUtils.inspectImage(getApplication(), uri)
                .onSuccess { res ->
                    _uiState.value = _uiState.value.copy(exifInspecting = false, exifResult = res)
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(
                        exifInspecting = false,
                        exifError = err.localizedMessage ?: "Failed to read EXIF metadata."
                    )
                }
        }
    }

    fun stripExifFromCurrent(onReady: (ExifStripResult) -> Unit) {
        val uri = _uiState.value.exifResult?.sourceUri ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(exifStripping = true, exifError = null)
            ExifMetadataUtils.stripExifMetadata(getApplication(), uri)
                .onSuccess { res ->
                    _uiState.value = _uiState.value.copy(exifStripping = false, exifStripResult = res)
                    onReady(res)
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(
                        exifStripping = false,
                        exifError = err.localizedMessage ?: "Failed to strip metadata."
                    )
                }
        }
    }

    // --- Regex Tester ---

    private fun recomputeRegex(
        pattern: String = _uiState.value.regexPattern,
        sample: String = _uiState.value.regexSampleText,
        ignoreCase: Boolean = _uiState.value.regexIgnoreCase,
        multiline: Boolean = _uiState.value.regexMultiline,
        dotAll: Boolean = _uiState.value.regexDotAll
    ) {
        val result = ProToolsUtils.evaluateRegex(pattern, sample, ignoreCase, multiline, dotAll)
        _uiState.value = _uiState.value.copy(
            regexPattern = pattern,
            regexSampleText = sample,
            regexIgnoreCase = ignoreCase,
            regexMultiline = multiline,
            regexDotAll = dotAll,
            regexResult = result
        )
    }

    fun updateRegexPattern(pattern: String) = recomputeRegex(pattern = pattern)
    fun updateRegexSample(sample: String) = recomputeRegex(sample = sample)
    fun toggleRegexIgnoreCase() = recomputeRegex(ignoreCase = !_uiState.value.regexIgnoreCase)
    fun toggleRegexMultiline() = recomputeRegex(multiline = !_uiState.value.regexMultiline)
    fun toggleRegexDotAll() = recomputeRegex(dotAll = !_uiState.value.regexDotAll)
    fun applyRegexPreset(preset: RegexPreset) =
        recomputeRegex(pattern = preset.pattern, sample = preset.sampleText)

    // --- Markdown Editor & Export ---

    fun updateMarkdownInput(text: String) {
        _uiState.value = _uiState.value.copy(markdownInput = text, markdownExportStatus = null)
    }

    fun exportMarkdownToHtml(onReady: (ExportedHtmlResult) -> Unit) {
        val md = _uiState.value.markdownInput
        viewModelScope.launch {
            ProToolsUtils.exportMarkdownHtml(getApplication(), "ToolCuts Note", md)
                .onSuccess { res ->
                    _uiState.value = _uiState.value.copy(
                        markdownHtmlExport = res,
                        markdownExportStatus = "HTML exported (${res.fileName})"
                    )
                    onReady(res)
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(
                        markdownExportStatus = err.localizedMessage ?: "HTML export failed"
                    )
                }
        }
    }

    fun exportMarkdownToPdf(onReady: (ExportedPdfResult) -> Unit) {
        val plain = ProToolsUtils.stripMarkdownToPlainText(_uiState.value.markdownInput)
        viewModelScope.launch {
            PdfAndImageUtils.exportTextToPdf(getApplication(), "ToolCuts Markdown Note", plain)
                .onSuccess { res ->
                    _uiState.value = _uiState.value.copy(
                        markdownPdfExport = res,
                        markdownExportStatus = "PDF exported (${res.pageCount} page(s))"
                    )
                    onReady(res)
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(
                        markdownExportStatus = err.localizedMessage ?: "PDF export failed"
                    )
                }
        }
    }

    // --- NFC Tag Reader & Writer ---

    fun refreshNfcAvailability() {
        _uiState.value = _uiState.value.copy(
            nfcAvailability = NfcTagHelper.checkAvailability(getApplication())
        )
    }

    fun setNfcWriteType(type: NfcWriteType) {
        val defaultPrimary = when (type) {
            NfcWriteType.URL -> "https://toolcuts.app"
            NfcWriteType.TEXT -> ""
            NfcWriteType.WIFI -> _uiState.value.networkSnapshot.let {
                if (it.isConnected && it.transportLabel == "Wi-Fi") "" else ""
            }
        }
        _uiState.value = _uiState.value.copy(
            nfcWriteType = type,
            nfcWritePrimary = if (_uiState.value.nfcWritePrimary.startsWith("http") && type != NfcWriteType.URL) defaultPrimary else _uiState.value.nfcWritePrimary,
            nfcStatusMessage = null
        )
    }

    fun updateNfcWritePrimary(text: String) {
        _uiState.value = _uiState.value.copy(nfcWritePrimary = text)
    }

    fun updateNfcWriteWifiPassword(password: String) {
        _uiState.value = _uiState.value.copy(nfcWriteWifiPassword = password)
    }

    fun toggleNfcWriteArmed() {
        val arm = !_uiState.value.nfcWriteArmed
        if (arm) {
            val preview = NfcTagHelper.buildNdefMessage(
                _uiState.value.nfcWriteType,
                _uiState.value.nfcWritePrimary,
                _uiState.value.nfcWriteWifiPassword
            )
            if (preview.isFailure) {
                _uiState.value = _uiState.value.copy(
                    nfcWriteArmed = false,
                    nfcStatusMessage = preview.exceptionOrNull()?.localizedMessage ?: "Invalid payload."
                )
                return
            }
        }
        _uiState.value = _uiState.value.copy(
            nfcWriteArmed = arm,
            nfcStatusMessage = if (arm) "Ready to write — tap a writable NFC tag to the back of your phone." else "Write mode cancelled."
        )
    }

    fun onNfcTagDiscovered(tag: Tag) {
        viewModelScope.launch(Dispatchers.IO) {
            val state = _uiState.value
            if (state.nfcWriteArmed) {
                val msgRes = NfcTagHelper.buildNdefMessage(
                    type = state.nfcWriteType,
                    primaryInput = state.nfcWritePrimary,
                    wifiPassword = state.nfcWriteWifiPassword
                )
                val msg = msgRes.getOrElse { err ->
                    _uiState.value = _uiState.value.copy(
                        nfcWriteArmed = false,
                        nfcStatusMessage = err.localizedMessage ?: "Invalid NFC payload."
                    )
                    return@launch
                }
                NfcTagHelper.writeMessage(tag, msg)
                    .onSuccess { bytesWritten ->
                        val updatedSnap = NfcTagHelper.readTag(tag)
                        _uiState.value = _uiState.value.copy(
                            nfcWriteArmed = false,
                            nfcLastTag = updatedSnap,
                            nfcStatusMessage = "Wrote ${state.nfcWriteType.label} record ($bytesWritten B) to tag ${updatedSnap.uidHex}."
                        )
                    }
                    .onFailure { err ->
                        _uiState.value = _uiState.value.copy(
                            nfcWriteArmed = false,
                            nfcStatusMessage = "Write failed: ${err.localizedMessage ?: "Unknown error"}"
                        )
                    }
            } else {
                val snap = NfcTagHelper.readTag(tag)
                _uiState.value = _uiState.value.copy(
                    nfcLastTag = snap,
                    nfcStatusMessage = "Tag ${snap.uidHex} read (${snap.records.size} record(s))."
                )
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        speedTestJob?.cancel()
        wifiMonitorJob?.cancel()
        if (textRecognizerInitialized) {
            runCatching { textRecognizer.close() }
        }
    }
}
