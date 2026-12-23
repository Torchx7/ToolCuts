package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.BaseConversionResult
import com.example.core.BitwiseOp
import com.example.core.ChmodState
import com.example.core.CronExplanationResult
import com.example.core.DevProUtils
import com.example.core.ExportedPdfResult
import com.example.core.IdFormat
import com.example.core.MusicToolsEngine
import com.example.core.NetPortScannerUtils
import com.example.core.PdfLabUtils
import com.example.core.PdfLoadedDoc
import com.example.core.PitchNoteReading
import com.example.core.PitchTunerEngine
import com.example.core.PortScanSummary
import com.example.core.RandomizerUtils
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.security.SecureRandom

data class UltraSuiteUiState(
    // 1. Cron Explainer
    val cronInput: String = "0 9 * * MON-FRI",
    val cronResult: CronExplanationResult = CronExplanationResult(),
    // 2. UUID / ULID / NanoID
    val idFormat: IdFormat = IdFormat.UUID_V4,
    val idCount: Int = 5,
    val idUppercase: Boolean = false,
    val idStripDashes: Boolean = false,
    val nanoLength: Int = 21,
    val generatedIds: List<String> = emptyList(),
    // 3. Chmod Calculator
    val chmodState: ChmodState = ChmodState(),
    val chmodOctalInput: String = "755",
    val chmodError: String? = null,
    // 4. Number Base & Bitwise
    val baseInput: String = "255",
    val baseInputRadix: Int = 10,
    val baseResult: BaseConversionResult = BaseConversionResult(),
    val bitAInput: String = "12",
    val bitBInput: String = "10",
    val bitOp: BitwiseOp = BitwiseOp.AND,
    val bitResult: BaseConversionResult = BaseConversionResult(),
    // 5. TCP Port Scanner
    val portHostInput: String = "127.0.0.1",
    val portSpecInput: String = "80,443,8080,8787",
    val isScanningPorts: Boolean = false,
    val portScanSummary: PortScanSummary? = null,
    val portScanError: String? = null,
    // 6. Metronome & Pitch Tuner
    val metronomeRunning: Boolean = false,
    val metronomeBpm: Int = 120,
    val metronomeBeatsPerBar: Int = 4,
    val metronomeCurrentBeat: Int = 0,
    val metronomeVibrate: Boolean = false,
    val tunerRunning: Boolean = false,
    val tunerReading: PitchNoteReading? = null,
    val tunerError: String? = null,
    // 7. PDF Extractor & Page Reorder
    val pdfDoc: PdfLoadedDoc? = null,
    val pdfBusy: Boolean = false,
    val pdfExtractedText: String = "",
    val pdfExported: ExportedPdfResult? = null,
    val pdfError: String? = null,
    // 8. Dice, Coin Flip & Decision Wheel
    val diceCount: Int = 2,
    val diceSides: Int = 6,
    val diceResults: List<Int> = emptyList(),
    val diceHistory: List<String> = emptyList(),
    val coinLastHeads: Boolean? = null,
    val coinHeadsCount: Int = 0,
    val coinTailsCount: Int = 0,
    val wheelOptionsText: String = "Pizza, Sushi, Tacos, Burgers, Salad",
    val wheelOptions: List<String> = listOf("Pizza", "Sushi", "Tacos", "Burgers", "Salad"),
    val wheelTargetRotationDeg: Float = 0f,
    val wheelWinner: String? = null
)

class UltraSuiteViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(UltraSuiteUiState())
    val uiState: StateFlow<UltraSuiteUiState> = _uiState.asStateFlow()

    private val pitchTunerEngine = PitchTunerEngine()
    private val rng = SecureRandom()
    private var metronomeJob: Job? = null
    private val tapTimes = mutableListOf<Long>()

    init {
        evaluateCron()
        regenerateIds()
        updateBaseInput(_uiState.value.baseInput, _uiState.value.baseInputRadix)
        recomputeBitwise()
    }

    // --- 1. Cron Explainer ---
    fun updateCronInput(expr: String) {
        _uiState.value = _uiState.value.copy(cronInput = expr)
        evaluateCron()
    }

    fun evaluateCron() {
        _uiState.value = _uiState.value.copy(
            cronResult = DevProUtils.explainCron(_uiState.value.cronInput)
        )
    }

    // --- 2. ID Generator ---
    fun setIdFormat(format: IdFormat) {
        _uiState.value = _uiState.value.copy(idFormat = format)
        regenerateIds()
    }

    fun setIdCount(count: Int) {
        _uiState.value = _uiState.value.copy(idCount = count.coerceIn(1, 20))
        regenerateIds()
    }

    fun toggleIdUppercase() {
        _uiState.value = _uiState.value.copy(idUppercase = !_uiState.value.idUppercase)
        regenerateIds()
    }

    fun toggleIdStripDashes() {
        _uiState.value = _uiState.value.copy(idStripDashes = !_uiState.value.idStripDashes)
        regenerateIds()
    }

    fun setNanoLength(length: Int) {
        _uiState.value = _uiState.value.copy(nanoLength = length.coerceIn(6, 36))
        regenerateIds()
    }

    fun regenerateIds() {
        val st = _uiState.value
        val ids = DevProUtils.generateIds(
            format = st.idFormat,
            count = st.idCount,
            uppercase = st.idUppercase,
            stripDashes = st.idStripDashes,
            nanoLength = st.nanoLength
        )
        _uiState.value = st.copy(generatedIds = ids)
    }

    // --- 3. Chmod Calculator ---
    fun updateChmodState(transform: (ChmodState) -> ChmodState) {
        val next = transform(_uiState.value.chmodState)
        _uiState.value = _uiState.value.copy(
            chmodState = next,
            chmodOctalInput = next.octalString,
            chmodError = null
        )
    }

    fun updateChmodOctalInput(raw: String) {
        _uiState.value = _uiState.value.copy(chmodOctalInput = raw)
        if (raw.trim().length in 3..4) {
            DevProUtils.chmodFromOctal(raw)
                .onSuccess { st ->
                    _uiState.value = _uiState.value.copy(chmodState = st, chmodError = null)
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(chmodError = err.localizedMessage)
                }
        }
    }

    // --- 4. Number Base & Bitwise ---
    fun updateBaseInput(raw: String, radix: Int = _uiState.value.baseInputRadix) {
        _uiState.value = _uiState.value.copy(
            baseInput = raw,
            baseInputRadix = radix,
            baseResult = DevProUtils.parseNumberBase(raw, radix)
        )
    }

    fun updateBitwiseOperands(a: String = _uiState.value.bitAInput, b: String = _uiState.value.bitBInput, op: BitwiseOp = _uiState.value.bitOp) {
        _uiState.value = _uiState.value.copy(bitAInput = a, bitBInput = b, bitOp = op)
        recomputeBitwise()
    }

    private fun recomputeBitwise() {
        val st = _uiState.value
        val av = DevProUtils.parseNumberBase(st.bitAInput, 10)
        val bv = DevProUtils.parseNumberBase(st.bitBInput, 10)
        if (av.error != null || (st.bitOp != BitwiseOp.NOT_A && bv.error != null)) {
            _uiState.value = st.copy(bitResult = BaseConversionResult(error = "Enter valid decimal integers."))
            return
        }
        _uiState.value = st.copy(bitResult = DevProUtils.computeBitwise(av.value, bv.value, st.bitOp))
    }

    // --- 5. TCP Port Scanner ---
    fun updatePortScanInputs(host: String = _uiState.value.portHostInput, spec: String = _uiState.value.portSpecInput) {
        _uiState.value = _uiState.value.copy(portHostInput = host, portSpecInput = spec, portScanError = null)
    }

    fun applyPortPreset(ports: List<Int>) {
        _uiState.value = _uiState.value.copy(portSpecInput = ports.joinToString(","), portScanError = null)
    }

    fun runPortScan() {
        val st = _uiState.value
        val parsed = NetPortScannerUtils.parsePortSpec(st.portSpecInput)
        val ports = parsed.getOrElse { err ->
            _uiState.value = st.copy(portScanError = err.localizedMessage)
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isScanningPorts = true, portScanError = null, portScanSummary = null)
            NetPortScannerUtils.scanPorts(st.portHostInput, ports)
                .onSuccess { summary ->
                    _uiState.value = _uiState.value.copy(isScanningPorts = false, portScanSummary = summary)
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(
                        isScanningPorts = false,
                        portScanError = err.localizedMessage ?: "Port scan failed."
                    )
                }
        }
    }

    // --- 6. Metronome & Pitch Tuner ---
    fun updateMetronomeBpm(bpm: Int) {
        _uiState.value = _uiState.value.copy(metronomeBpm = bpm.coerceIn(40, 220))
    }

    fun setMetronomeBeatsPerBar(beats: Int) {
        _uiState.value = _uiState.value.copy(metronomeBeatsPerBar = beats.coerceIn(2, 8), metronomeCurrentBeat = 0)
    }

    fun toggleMetronomeVibrate() {
        _uiState.value = _uiState.value.copy(metronomeVibrate = !_uiState.value.metronomeVibrate)
    }

    fun tapTempo() {
        val now = System.currentTimeMillis()
        if (tapTimes.isNotEmpty() && now - tapTimes.last() > 2600L) tapTimes.clear()
        tapTimes.add(now)
        MusicToolsEngine.calculateTapBpm(tapTimes)?.let { bpm ->
            _uiState.value = _uiState.value.copy(metronomeBpm = bpm.coerceIn(40, 220))
        }
    }

    fun toggleMetronome() {
        if (_uiState.value.metronomeRunning) {
            stopMetronome()
            return
        }
        _uiState.value = _uiState.value.copy(metronomeRunning = true, metronomeCurrentBeat = 0)
        metronomeJob = viewModelScope.launch {
            var beat = 0
            while (isActive) {
                val st = _uiState.value
                val beatsPerBar = st.metronomeBeatsPerBar.coerceAtLeast(1)
                beat = (beat % beatsPerBar) + 1
                _uiState.value = st.copy(metronomeCurrentBeat = beat)
                MusicToolsEngine.playClickBurst(accent = beat == 1)
                if (st.metronomeVibrate) buzzShort(if (beat == 1) 45L else 20L)
                val intervalMs = (60_000L / st.metronomeBpm.coerceIn(40, 220))
                delay(intervalMs)
            }
        }
    }

    fun stopMetronome() {
        metronomeJob?.cancel()
        metronomeJob = null
        _uiState.value = _uiState.value.copy(metronomeRunning = false, metronomeCurrentBeat = 0)
    }

    fun startTuner() {
        _uiState.value = _uiState.value.copy(tunerRunning = true, tunerError = null)
        pitchTunerEngine.start(
            scope = viewModelScope,
            onReading = { reading ->
                _uiState.value = _uiState.value.copy(tunerReading = reading)
            },
            onError = { msg ->
                _uiState.value = _uiState.value.copy(tunerRunning = false, tunerError = msg)
            }
        )
    }

    fun stopTuner() {
        pitchTunerEngine.stop()
        _uiState.value = _uiState.value.copy(tunerRunning = false)
    }

    // --- 7. PDF Extractor & Page Reorder ---
    fun loadPdf(uri: Uri) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(pdfBusy = true, pdfError = null, pdfExtractedText = "", pdfExported = null)
            PdfLabUtils.loadPdfPages(getApplication(), uri)
                .onSuccess { doc ->
                    _uiState.value = _uiState.value.copy(pdfBusy = false, pdfDoc = doc)
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(pdfBusy = false, pdfError = err.localizedMessage ?: "Failed to load PDF.")
                }
        }
    }

    fun togglePdfPageIncluded(index: Int) {
        val doc = _uiState.value.pdfDoc ?: return
        val updated = doc.pages.mapIndexed { i, p -> if (i == index) p.copy(included = !p.included) else p }
        _uiState.value = _uiState.value.copy(pdfDoc = doc.copy(pages = updated))
    }

    fun movePdfPage(index: Int, delta: Int) {
        val doc = _uiState.value.pdfDoc ?: return
        val target = index + delta
        if (target !in doc.pages.indices) return
        val list = doc.pages.toMutableList()
        val item = list.removeAt(index)
        list.add(target, item)
        _uiState.value = _uiState.value.copy(pdfDoc = doc.copy(pages = list))
    }

    fun exportReorderedPdf(onReady: (ExportedPdfResult) -> Unit) {
        val doc = _uiState.value.pdfDoc ?: return
        val selected = doc.pages.filter { it.included }.map { it.originalIndex }
        if (selected.isEmpty()) {
            _uiState.value = _uiState.value.copy(pdfError = "Keep at least one page checked.")
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(pdfBusy = true, pdfError = null)
            PdfLabUtils.exportReorderedPdf(getApplication(), doc.uri, selected)
                .onSuccess { res ->
                    _uiState.value = _uiState.value.copy(pdfBusy = false, pdfExported = res)
                    onReady(res)
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(pdfBusy = false, pdfError = err.localizedMessage)
                }
        }
    }

    fun extractPdfText() {
        val doc = _uiState.value.pdfDoc ?: return
        val selected = doc.pages.filter { it.included }.map { it.originalIndex }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(pdfBusy = true, pdfError = null)
            PdfLabUtils.extractTextViaOcr(getApplication(), doc.uri, selected)
                .onSuccess { text ->
                    _uiState.value = _uiState.value.copy(pdfBusy = false, pdfExtractedText = text)
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(pdfBusy = false, pdfError = err.localizedMessage)
                }
        }
    }

    // --- 8. Dice, Coin Flip & Decision Wheel ---
    fun setDiceConfig(count: Int = _uiState.value.diceCount, sides: Int = _uiState.value.diceSides) {
        _uiState.value = _uiState.value.copy(diceCount = count.coerceIn(1, 6), diceSides = sides)
    }

    fun rollDice() {
        val st = _uiState.value
        val results = RandomizerUtils.rollDice(st.diceCount, st.diceSides)
        val entry = "${st.diceCount}d${st.diceSides} → ${results.joinToString(" + ")} = ${results.sum()}"
        _uiState.value = st.copy(
            diceResults = results,
            diceHistory = (listOf(entry) + st.diceHistory).take(6)
        )
    }

    fun flipCoin() {
        val isHeads = RandomizerUtils.flipCoin()
        val st = _uiState.value
        _uiState.value = st.copy(
            coinLastHeads = isHeads,
            coinHeadsCount = st.coinHeadsCount + if (isHeads) 1 else 0,
            coinTailsCount = st.coinTailsCount + if (!isHeads) 1 else 0
        )
    }

    fun resetCoinTally() {
        _uiState.value = _uiState.value.copy(coinLastHeads = null, coinHeadsCount = 0, coinTailsCount = 0)
    }

    fun updateWheelOptionsText(raw: String) {
        _uiState.value = _uiState.value.copy(
            wheelOptionsText = raw,
            wheelOptions = RandomizerUtils.parseWheelOptions(raw),
            wheelWinner = null
        )
    }

    fun spinWheel() {
        val opts = _uiState.value.wheelOptions
        if (opts.size < 2) return
        val extraTurns = 4 + rng.nextInt(4)
        val randomOffset = rng.nextFloat() * 360f
        val nextAngle = _uiState.value.wheelTargetRotationDeg + extraTurns * 360f + randomOffset
        val winnerIdx = RandomizerUtils.wheelWinnerIndex(opts.size, nextAngle)
        _uiState.value = _uiState.value.copy(
            wheelTargetRotationDeg = nextAngle,
            wheelWinner = opts.getOrNull(winnerIdx)
        )
    }

    private fun buzzShort(durationMs: Long) {
        runCatching {
            val ctx = getApplication<Application>()
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return
            if (!vibrator.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(durationMs)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopMetronome()
        stopTuner()
    }
}
