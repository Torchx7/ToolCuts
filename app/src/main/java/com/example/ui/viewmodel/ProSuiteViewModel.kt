package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AudioMemoRecorder
import com.example.core.ConvertedImageItem
import com.example.core.CsvTablePreview
import com.example.core.DevProductivityUtils
import com.example.core.DiffReport
import com.example.core.ExtractedFrameResult
import com.example.core.HttpClientResponse
import com.example.core.ImageOutputFormat
import com.example.core.JwtDecodedResult
import com.example.core.MediaProUtils
import com.example.core.NetSecurityProUtils
import com.example.core.SensorsFieldUtils
import com.example.core.SslCertificateReport
import com.example.core.ToneGeneratorEngine
import com.example.core.TotpConfig
import com.example.core.TrimmedVideoResult
import com.example.core.VideoMetadataInfo
import com.example.core.VoiceMemoItem
import com.example.core.WorldClockEntry
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class PomodoroPhase(val label: String) {
    FOCUS("Focus"),
    SHORT_BREAK("Short Break"),
    LONG_BREAK("Long Break")
}

data class ProSuiteUiState(
    // 1. Metal / Magnetometer
    val hasMagnetometer: Boolean = false,
    val magUt: Float = 0f,
    val magPeakUt: Float = 0f,
    val magBaselineUt: Float = 0f,
    val metalAlertThresholdUt: Float = 60f,
    // 2. Light & Proximity
    val hasLightSensor: Boolean = false,
    val hasProximitySensor: Boolean = false,
    val luxValue: Float = 0f,
    val proximityCm: Float = 0f,
    val proximityMaxCm: Float = 5f,
    // 3. Barometer
    val hasBarometer: Boolean = false,
    val pressureHpa: Float = 0f,
    val seaLevelRefHpa: Float = SensorsFieldUtils.STANDARD_SEA_LEVEL_HPA,
    val pressureHistory: List<Float> = emptyList(),
    // 4. Ruler & Protractor
    val rulerScale: Float = 1f,
    val rulerUseInches: Boolean = false,
    val protractorAngleDeg: Float = 45f,
    // 5. Video Frame & Trim
    val videoInfo: VideoMetadataInfo? = null,
    val videoBusy: Boolean = false,
    val videoFrameMs: Long = 0L,
    val videoTrimStartMs: Long = 0L,
    val videoTrimEndMs: Long = 5000L,
    val extractedFrame: ExtractedFrameResult? = null,
    val trimmedVideo: TrimmedVideoResult? = null,
    val videoError: String? = null,
    // 6. Bulk Image Resizer / Format Converter
    val converterSelectedUris: List<Uri> = emptyList(),
    val converterFormat: ImageOutputFormat = ImageOutputFormat.WEBP,
    val converterMaxDim: Int = 1280,
    val converterQuality: Int = 82,
    val converterBusy: Boolean = false,
    val converterResults: List<ConvertedImageItem> = emptyList(),
    val converterError: String? = null,
    // 7. Voice Recorder & Waveform
    val isRecordingMemo: Boolean = false,
    val memoElapsedMs: Long = 0L,
    val memoWaveform: List<Float> = emptyList(),
    val recordedMemos: List<VoiceMemoItem> = emptyList(),
    val playingMemoName: String? = null,
    val memoError: String? = null,
    // 8. Morse Code
    val morseTextInput: String = "SOS TOOLCUTS",
    val morseOutput: String = "... --- ... / - --- --- .-.. -.-. ..- - ...",
    val morseCodeInput: String = "... --- ...",
    val morseDecodedText: String = "SOS",
    val isPlayingMorse: Boolean = false,
    // 9. JWT Decoder
    val jwtInput: String = "",
    val jwtResult: JwtDecodedResult = JwtDecodedResult(),
    // 10. SSL Certificate Inspector
    val sslHostInput: String = "cloudflare.com",
    val sslBusy: Boolean = false,
    val sslReport: SslCertificateReport? = null,
    val sslError: String? = null,
    // 11. TOTP / 2FA Generator
    val totpInput: String = "JBSWY3DPEHPK3PXP",
    val totpConfig: TotpConfig = TotpConfig(issuer = "Demo", label = "Sample", secretBase32 = "JBSWY3DPEHPK3PXP"),
    val totpCode: String = "------",
    val totpSecondsLeft: Int = 30,
    val totpError: String? = null,
    // 12. HTTP Request Tester
    val httpMethod: String = "GET",
    val httpUrl: String = "https://httpbin.org/get",
    val httpHeaders: String = "Accept: application/json",
    val httpBody: String = "",
    val httpBusy: Boolean = false,
    val httpResponse: HttpClientResponse? = null,
    // 13. Unix Timestamp & World Clocks
    val nowEpochSec: Long = System.currentTimeMillis() / 1000L,
    val epochInput: String = (System.currentTimeMillis() / 1000L).toString(),
    val epochUtcResult: String = "",
    val epochLocalResult: String = "",
    val epochError: String? = null,
    val isoInput: String = "2026-12-23 12:00:00",
    val isoEpochResult: String = "",
    val worldClocks: List<WorldClockEntry> = emptyList(),
    // 14. Text Diff Checker
    val diffLeft: String = "server=cloudflare\ntimeout=5\nretries=2\nmode=standard",
    val diffRight: String = "server=cloudflare\ntimeout=8\nretries=3\nmode=quick\nfailover=true",
    val diffReport: DiffReport = DiffReport(),
    // 15. CSV <-> JSON Converter
    val csvJsonInput: String = "name,category,version\nToolCuts Raft,Utility,1.5\nSpeed Test,Network,1.2",
    val csvJsonOutput: String = "",
    val csvPreview: CsvTablePreview = CsvTablePreview(),
    val csvJsonError: String? = null,
    // 16. Pomodoro & Interval Timer
    val pomoPhase: PomodoroPhase = PomodoroPhase.FOCUS,
    val pomoFocusMin: Int = 25,
    val pomoShortBreakMin: Int = 5,
    val pomoLongBreakMin: Int = 15,
    val pomoRoundsTarget: Int = 4,
    val pomoCompletedRounds: Int = 0,
    val pomoRemainingSec: Int = 25 * 60,
    val pomoRunning: Boolean = false
)

class ProSuiteViewModel(application: Application) : AndroidViewModel(application), SensorEventListener {

    private val sensorManager = application.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val magSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
    private val lightSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT)
    private val proxSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_PROXIMITY)
    private val pressureSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_PRESSURE)
    private val cameraManager = application.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    private val rearFlashId = runCatching {
        cameraManager?.cameraIdList?.firstOrNull { id ->
            val ch = cameraManager.getCameraCharacteristics(id)
            ch.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                ch.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        }
    }.getOrNull()

    private val memoRecorder = AudioMemoRecorder(application)
    private val toneEngine = ToneGeneratorEngine()

    private val _uiState = MutableStateFlow(
        ProSuiteUiState(
            hasMagnetometer = magSensor != null,
            hasLightSensor = lightSensor != null,
            hasProximitySensor = proxSensor != null,
            hasBarometer = pressureSensor != null,
            proximityMaxCm = proxSensor?.maximumRange ?: 5f
        )
    )
    val uiState: StateFlow<ProSuiteUiState> = _uiState.asStateFlow()

    private var envSensorsActive = false
    private var lastMetalBuzzMs = 0L
    private var memoJob: Job? = null
    private var morseJob: Job? = null
    private var totpTickerJob: Job? = null
    private var pomoJob: Job? = null

    init {
        val nowMs = System.currentTimeMillis()
        val nowSec = nowMs / 1000L
        _uiState.value = _uiState.value.copy(
            nowEpochSec = nowSec,
            epochInput = nowSec.toString(),
            epochUtcResult = DevProductivityUtils.formatMillisUtc(nowMs),
            epochLocalResult = DevProductivityUtils.formatMillisLocal(nowMs),
            worldClocks = DevProductivityUtils.buildWorldClocks(nowMs),
            diffReport = DevProductivityUtils.computeLineDiff(_uiState.value.diffLeft, _uiState.value.diffRight),
            morseOutput = SensorsFieldUtils.textToMorse(_uiState.value.morseTextInput)
        )
        convertCsvToJson()
        refreshTotpCode()
        startClockAndTotpTickers()
    }

    private fun startClockAndTotpTickers() {
        totpTickerJob?.cancel()
        totpTickerJob = viewModelScope.launch {
            while (isActive) {
                refreshTotpCode()
                val nowMs = System.currentTimeMillis()
                _uiState.value = _uiState.value.copy(
                    nowEpochSec = nowMs / 1000L,
                    worldClocks = DevProductivityUtils.buildWorldClocks(nowMs)
                )
                delay(1000L)
            }
        }
    }

    // --- 1-3: Environmental Sensors ---

    fun startEnvironmentSensors() {
        if (envSensorsActive) return
        val sm = sensorManager ?: return
        envSensorsActive = true
        magSensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
        lightSensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
        proxSensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
        pressureSensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
    }

    fun stopEnvironmentSensors() {
        if (!envSensorsActive) return
        envSensorsActive = false
        sensorManager?.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_MAGNETIC_FIELD -> {
                val mag = SensorsFieldUtils.magneticMagnitudeUt(event.values[0], event.values[1], event.values[2])
                val st = _uiState.value
                val base = if (st.magBaselineUt <= 0f) mag else st.magBaselineUt
                val peak = maxOf(st.magPeakUt, mag)
                _uiState.value = st.copy(magUt = mag, magPeakUt = peak, magBaselineUt = base)
                val delta = kotlin.math.abs(mag - base)
                val now = System.currentTimeMillis()
                if (delta >= st.metalAlertThresholdUt && now - lastMetalBuzzMs > 700L) {
                    lastMetalBuzzMs = now
                    buzzShort(40L)
                }
            }
            Sensor.TYPE_LIGHT -> {
                _uiState.value = _uiState.value.copy(luxValue = event.values[0].coerceAtLeast(0f))
            }
            Sensor.TYPE_PROXIMITY -> {
                _uiState.value = _uiState.value.copy(proximityCm = event.values[0].coerceAtLeast(0f))
            }
            Sensor.TYPE_PRESSURE -> {
                val hpa = event.values[0]
                if (hpa > 0f) {
                    val hist = (_uiState.value.pressureHistory + hpa).takeLast(24)
                    _uiState.value = _uiState.value.copy(pressureHpa = hpa, pressureHistory = hist)
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    fun calibrateMetalBaseline() {
        val curr = _uiState.value.magUt
        _uiState.value = _uiState.value.copy(magBaselineUt = curr, magPeakUt = curr)
    }

    fun updateMetalThreshold(ut: Float) {
        _uiState.value = _uiState.value.copy(metalAlertThresholdUt = ut.coerceIn(15f, 200f))
    }

    fun calibrateSeaLevelPressure(hpa: Float) {
        _uiState.value = _uiState.value.copy(seaLevelRefHpa = hpa.coerceIn(950f, 1060f))
    }

    // --- 4: Ruler & Protractor ---
    fun toggleRulerUnit() { _uiState.value = _uiState.value.copy(rulerUseInches = !_uiState.value.rulerUseInches) }
    fun updateRulerScale(scale: Float) { _uiState.value = _uiState.value.copy(rulerScale = scale.coerceIn(0.8f, 1.25f)) }
    fun updateProtractorAngle(deg: Float) { _uiState.value = _uiState.value.copy(protractorAngleDeg = deg.coerceIn(0f, 180f)) }

    // --- 5: Video Frame Extractor & Trim ---
    fun loadVideo(uri: Uri) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                videoBusy = true, videoError = null, extractedFrame = null, trimmedVideo = null
            )
            MediaProUtils.inspectVideo(getApplication(), uri)
                .onSuccess { info ->
                    _uiState.value = _uiState.value.copy(
                        videoBusy = false,
                        videoInfo = info,
                        videoFrameMs = (info.durationMs / 2L).coerceAtLeast(0L),
                        videoTrimStartMs = 0L,
                        videoTrimEndMs = info.durationMs.coerceAtMost(10_000L).coerceAtLeast(0L)
                    )
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(videoBusy = false, videoError = err.localizedMessage)
                }
        }
    }

    fun updateVideoFrameMs(ms: Long) { _uiState.value = _uiState.value.copy(videoFrameMs = ms) }
    fun updateVideoTrimRange(startMs: Long, endMs: Long) {
        _uiState.value = _uiState.value.copy(videoTrimStartMs = startMs, videoTrimEndMs = endMs)
    }

    fun extractCurrentVideoFrame(onReady: (ExtractedFrameResult) -> Unit) {
        val info = _uiState.value.videoInfo ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(videoBusy = true, videoError = null)
            MediaProUtils.extractVideoFrame(getApplication(), info.uri, _uiState.value.videoFrameMs)
                .onSuccess { res ->
                    _uiState.value = _uiState.value.copy(videoBusy = false, extractedFrame = res)
                    onReady(res)
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(videoBusy = false, videoError = err.localizedMessage)
                }
        }
    }

    fun trimCurrentVideo(onReady: (TrimmedVideoResult) -> Unit) {
        val info = _uiState.value.videoInfo ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(videoBusy = true, videoError = null)
            MediaProUtils.trimVideoClip(
                getApplication(), info.uri, _uiState.value.videoTrimStartMs, _uiState.value.videoTrimEndMs
            )
                .onSuccess { res ->
                    _uiState.value = _uiState.value.copy(videoBusy = false, trimmedVideo = res)
                    onReady(res)
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(videoBusy = false, videoError = err.localizedMessage)
                }
        }
    }

    // --- 6: Bulk Image Resizer & Format Converter ---
    fun setConverterImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        _uiState.value = _uiState.value.copy(converterSelectedUris = uris, converterResults = emptyList(), converterError = null)
    }
    fun setConverterFormat(fmt: ImageOutputFormat) { _uiState.value = _uiState.value.copy(converterFormat = fmt) }
    fun setConverterMaxDim(px: Int) { _uiState.value = _uiState.value.copy(converterMaxDim = px) }
    fun setConverterQuality(q: Int) { _uiState.value = _uiState.value.copy(converterQuality = q.coerceIn(20, 100)) }

    fun runBulkConvert(onReady: (List<ConvertedImageItem>) -> Unit) {
        val uris = _uiState.value.converterSelectedUris
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(converterBusy = true, converterError = null)
            MediaProUtils.bulkResizeAndConvert(
                getApplication(),
                uris,
                _uiState.value.converterFormat,
                _uiState.value.converterMaxDim,
                _uiState.value.converterQuality
            )
                .onSuccess { res ->
                    _uiState.value = _uiState.value.copy(converterBusy = false, converterResults = res)
                    onReady(res)
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(converterBusy = false, converterError = err.localizedMessage)
                }
        }
    }

    // --- 7: Voice Recorder & Waveform ---
    fun toggleRecordMemo() {
        if (_uiState.value.isRecordingMemo) {
            memoJob?.cancel()
            val item = memoRecorder.stopRecording()
            _uiState.value = _uiState.value.copy(
                isRecordingMemo = false,
                recordedMemos = if (item != null) listOf(item) + _uiState.value.recordedMemos else _uiState.value.recordedMemos
            )
        } else {
            memoRecorder.startRecording()
                .onSuccess {
                    _uiState.value = _uiState.value.copy(
                        isRecordingMemo = true, memoElapsedMs = 0L, memoWaveform = emptyList(), memoError = null
                    )
                    memoJob = viewModelScope.launch {
                        while (isActive) {
                            val amp = memoRecorder.readAmplitudeNormalized()
                            val wave = (_uiState.value.memoWaveform + amp).takeLast(36)
                            _uiState.value = _uiState.value.copy(
                                memoElapsedMs = memoRecorder.currentElapsedMs(),
                                memoWaveform = wave
                            )
                            delay(100L)
                        }
                    }
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(memoError = err.localizedMessage ?: "Recording failed")
                }
        }
    }

    fun togglePlayMemo(item: VoiceMemoItem) {
        if (_uiState.value.playingMemoName == item.fileName) {
            memoRecorder.stopPlayback()
            _uiState.value = _uiState.value.copy(playingMemoName = null)
        } else {
            memoRecorder.play(item.file) {
                _uiState.value = _uiState.value.copy(playingMemoName = null)
            }.onSuccess {
                _uiState.value = _uiState.value.copy(playingMemoName = item.fileName, memoError = null)
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(memoError = err.localizedMessage)
            }
        }
    }

    fun deleteMemo(item: VoiceMemoItem) {
        if (_uiState.value.playingMemoName == item.fileName) memoRecorder.stopPlayback()
        runCatching { item.file.delete() }
        _uiState.value = _uiState.value.copy(
            recordedMemos = _uiState.value.recordedMemos.filterNot { it.fileName == item.fileName },
            playingMemoName = if (_uiState.value.playingMemoName == item.fileName) null else _uiState.value.playingMemoName
        )
    }

    // --- 8: Morse Code Translator & Playback ---
    fun updateMorseTextInput(text: String) {
        _uiState.value = _uiState.value.copy(
            morseTextInput = text,
            morseOutput = SensorsFieldUtils.textToMorse(text)
        )
    }

    fun updateMorseCodeInput(code: String) {
        _uiState.value = _uiState.value.copy(
            morseCodeInput = code,
            morseDecodedText = SensorsFieldUtils.morseToText(code)
        )
    }

    fun stopMorsePlayback() {
        morseJob?.cancel()
        morseJob = null
        rearFlashId?.let { runCatching { cameraManager?.setTorchMode(it, false) } }
        toneEngine.stop()
        _uiState.value = _uiState.value.copy(isPlayingMorse = false)
    }

    fun playMorse(useFlash: Boolean, useSound: Boolean, useVibrate: Boolean) {
        if (_uiState.value.isPlayingMorse) {
            stopMorsePlayback()
            return
        }
        if (!useFlash && !useSound && !useVibrate) return
        val pulses = SensorsFieldUtils.buildMorsePulses(_uiState.value.morseOutput)
        if (pulses.isEmpty()) return
        _uiState.value = _uiState.value.copy(isPlayingMorse = true)
        morseJob = viewModelScope.launch {
            try {
                for (p in pulses) {
                    if (!isActive) break
                    if (p.isOn) {
                        if (useFlash) rearFlashId?.let { runCatching { cameraManager?.setTorchMode(it, true) } }
                        if (useSound) toneEngine.start(viewModelScope, 700f)
                        if (useVibrate) buzzShort(p.durationMs)
                    } else {
                        if (useFlash) rearFlashId?.let { runCatching { cameraManager?.setTorchMode(it, false) } }
                        if (useSound) toneEngine.stop()
                    }
                    delay(p.durationMs)
                }
            } finally {
                rearFlashId?.let { runCatching { cameraManager?.setTorchMode(it, false) } }
                toneEngine.stop()
                _uiState.value = _uiState.value.copy(isPlayingMorse = false)
            }
        }
    }

    // --- 9: JWT Decoder ---
    fun updateJwtInput(token: String) {
        _uiState.value = _uiState.value.copy(
            jwtInput = token,
            jwtResult = NetSecurityProUtils.decodeJwt(token)
        )
    }

    // --- 10: SSL Inspector ---
    fun updateSslHost(host: String) { _uiState.value = _uiState.value.copy(sslHostInput = host) }
    fun inspectSsl() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(sslBusy = true, sslError = null, sslReport = null)
            NetSecurityProUtils.inspectSslCertificate(_uiState.value.sslHostInput)
                .onSuccess { rep -> _uiState.value = _uiState.value.copy(sslBusy = false, sslReport = rep) }
                .onFailure { err -> _uiState.value = _uiState.value.copy(sslBusy = false, sslError = err.localizedMessage) }
        }
    }

    // --- 11: TOTP / 2FA ---
    fun updateTotpInput(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.startsWith("otpauth://")) {
            NetSecurityProUtils.parseOtpAuthUri(trimmed)
                .onSuccess { cfg ->
                    _uiState.value = _uiState.value.copy(totpInput = trimmed, totpConfig = cfg, totpError = null)
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(totpInput = trimmed, totpError = err.localizedMessage)
                }
        } else {
            _uiState.value = _uiState.value.copy(
                totpInput = trimmed,
                totpConfig = TotpConfig(issuer = "", label = "Custom Key", secretBase32 = trimmed),
                totpError = null
            )
        }
        refreshTotpCode()
    }

    private fun refreshTotpCode() {
        val cfg = _uiState.value.totpConfig
        val nowSec = System.currentTimeMillis() / 1000L
        val left = cfg.periodSeconds - (nowSec % cfg.periodSeconds).toInt()
        NetSecurityProUtils.generateTotpCode(
            secretBase32 = cfg.secretBase32,
            epochSeconds = nowSec,
            periodSeconds = cfg.periodSeconds,
            digits = cfg.digits,
            algorithm = cfg.algorithm
        )
            .onSuccess { code ->
                _uiState.value = _uiState.value.copy(totpCode = code, totpSecondsLeft = left, totpError = null)
            }
            .onFailure { err ->
                _uiState.value = _uiState.value.copy(totpCode = "------", totpSecondsLeft = left, totpError = err.localizedMessage)
            }
    }

    // --- 12: HTTP Request Tester ---
    fun setHttpMethod(m: String) { _uiState.value = _uiState.value.copy(httpMethod = m) }
    fun updateHttpUrl(u: String) { _uiState.value = _uiState.value.copy(httpUrl = u) }
    fun updateHttpHeaders(h: String) { _uiState.value = _uiState.value.copy(httpHeaders = h) }
    fun updateHttpBody(b: String) { _uiState.value = _uiState.value.copy(httpBody = b) }

    fun sendHttpRequest() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(httpBusy = true)
            val st = _uiState.value
            val resp = NetSecurityProUtils.sendHttpRequest(st.httpMethod, st.httpUrl, st.httpHeaders, st.httpBody)
            _uiState.value = _uiState.value.copy(httpBusy = false, httpResponse = resp)
        }
    }

    // --- 13: Unix Timestamp & Timezones ---
    fun updateEpochInput(raw: String) {
        _uiState.value = _uiState.value.copy(epochInput = raw)
        DevProductivityUtils.parseEpochToMillis(raw)
            .onSuccess { ms ->
                _uiState.value = _uiState.value.copy(
                    epochUtcResult = DevProductivityUtils.formatMillisUtc(ms),
                    epochLocalResult = DevProductivityUtils.formatMillisLocal(ms),
                    epochError = null
                )
            }
            .onFailure { err ->
                _uiState.value = _uiState.value.copy(epochError = err.localizedMessage)
            }
    }

    fun setEpochToNow() = updateEpochInput((System.currentTimeMillis() / 1000L).toString())

    fun updateIsoInput(raw: String) {
        _uiState.value = _uiState.value.copy(isoInput = raw)
        DevProductivityUtils.parseIsoToEpochMs(raw)
            .onSuccess { ms ->
                _uiState.value = _uiState.value.copy(isoEpochResult = "${ms / 1000L} s  ($ms ms)")
            }
            .onFailure { err ->
                _uiState.value = _uiState.value.copy(isoEpochResult = err.localizedMessage ?: "Invalid date")
            }
    }

    // --- 14: Text Diff Checker ---
    fun updateDiffLeft(text: String) {
        _uiState.value = _uiState.value.copy(
            diffLeft = text,
            diffReport = DevProductivityUtils.computeLineDiff(text, _uiState.value.diffRight)
        )
    }

    fun updateDiffRight(text: String) {
        _uiState.value = _uiState.value.copy(
            diffRight = text,
            diffReport = DevProductivityUtils.computeLineDiff(_uiState.value.diffLeft, text)
        )
    }

    // --- 15: CSV <-> JSON ---
    fun updateCsvJsonInput(text: String) { _uiState.value = _uiState.value.copy(csvJsonInput = text) }

    fun convertCsvToJson() {
        DevProductivityUtils.csvToJson(_uiState.value.csvJsonInput)
            .onSuccess { (json, table) ->
                _uiState.value = _uiState.value.copy(csvJsonOutput = json, csvPreview = table, csvJsonError = null)
            }
            .onFailure { err ->
                _uiState.value = _uiState.value.copy(csvJsonError = err.localizedMessage)
            }
    }

    fun convertJsonToCsv() {
        DevProductivityUtils.jsonToCsv(_uiState.value.csvJsonInput)
            .onSuccess { (csv, table) ->
                _uiState.value = _uiState.value.copy(csvJsonOutput = csv, csvPreview = table, csvJsonError = null)
            }
            .onFailure { err ->
                _uiState.value = _uiState.value.copy(csvJsonError = err.localizedMessage)
            }
    }

    // --- 16: Pomodoro & Interval Timer ---
    fun applyPomodoroPreset(focusMin: Int, shortBreakMin: Int, longBreakMin: Int, rounds: Int) {
        pomoJob?.cancel()
        _uiState.value = _uiState.value.copy(
            pomoFocusMin = focusMin,
            pomoShortBreakMin = shortBreakMin,
            pomoLongBreakMin = longBreakMin,
            pomoRoundsTarget = rounds,
            pomoPhase = PomodoroPhase.FOCUS,
            pomoCompletedRounds = 0,
            pomoRemainingSec = focusMin * 60,
            pomoRunning = false
        )
    }

    fun togglePomodoro() {
        if (_uiState.value.pomoRunning) {
            pomoJob?.cancel()
            _uiState.value = _uiState.value.copy(pomoRunning = false)
        } else {
            _uiState.value = _uiState.value.copy(pomoRunning = true)
            pomoJob = viewModelScope.launch {
                while (isActive) {
                    delay(1000L)
                    val st = _uiState.value
                    if (st.pomoRemainingSec > 1) {
                        _uiState.value = st.copy(pomoRemainingSec = st.pomoRemainingSec - 1)
                    } else {
                        buzzShort(280L)
                        advancePomodoroPhase()
                    }
                }
            }
        }
    }

    fun skipPomodoroPhase() {
        advancePomodoroPhase()
    }

    fun resetPomodoro() {
        pomoJob?.cancel()
        _uiState.value = _uiState.value.copy(
            pomoPhase = PomodoroPhase.FOCUS,
            pomoCompletedRounds = 0,
            pomoRemainingSec = _uiState.value.pomoFocusMin * 60,
            pomoRunning = false
        )
    }

    private fun advancePomodoroPhase() {
        val st = _uiState.value
        val (nextPhase, nextRounds, nextSec) = when (st.pomoPhase) {
            PomodoroPhase.FOCUS -> {
                val r = st.pomoCompletedRounds + 1
                if (r % st.pomoRoundsTarget.coerceAtLeast(1) == 0) {
                    Triple(PomodoroPhase.LONG_BREAK, r, st.pomoLongBreakMin * 60)
                } else {
                    Triple(PomodoroPhase.SHORT_BREAK, r, st.pomoShortBreakMin * 60)
                }
            }
            PomodoroPhase.SHORT_BREAK, PomodoroPhase.LONG_BREAK -> {
                Triple(PomodoroPhase.FOCUS, st.pomoCompletedRounds, st.pomoFocusMin * 60)
            }
        }
        _uiState.value = st.copy(pomoPhase = nextPhase, pomoCompletedRounds = nextRounds, pomoRemainingSec = nextSec)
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
        stopEnvironmentSensors()
        memoJob?.cancel()
        morseJob?.cancel()
        totpTickerJob?.cancel()
        pomoJob?.cancel()
        memoRecorder.release()
        toneEngine.stop()
        rearFlashId?.let { runCatching { cameraManager?.setTorchMode(it, false) } }
    }
}
