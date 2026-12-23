package com.example.ui.viewmodel

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.display.DisplayManager
import android.os.Looper
import android.os.SystemClock
import android.view.Display
import android.view.Surface
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.CompassMath
import com.example.core.CompassSensorMode
import com.example.core.DecibelMeterEngine
import com.example.core.ToneGeneratorEngine
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

enum class TorchMode { OFF, STEADY, STROBE, SOS }

enum class UnitCategory(val label: String, val units: List<String>) {
    DATA_SIZE("Data Size", listOf("Bytes", "KB", "MB", "GB", "TB")),
    BANDWIDTH("Speed", listOf("Mbps", "MB/s", "Gbps", "Kbps")),
    TEMPERATURE("Temperature", listOf("°C", "°F", "K")),
    LENGTH("Length", listOf("mm", "cm", "m", "km", "in", "ft"))
}

enum class ToolCategoryFilter(val label: String) {
    ALL("All Tools"),
    SPEED_TEST("Speed Test"),
    DIAGNOSTICS("Diag & Explain"),
    OCR_PDF("OCR & PDF"),
    AUDIO("Sound & dB"),
    NETWORK("LAN & Ping"),
    FIELD_TOOLS("Compass, Level & Torch"),
    GPS_UNITS("GPS & Units"),
    SECURITY("Security & Timer"),
    DEVICE_DEV("Device & Dev"),
    WIFI_ANALYZER("Wi-Fi Scan"),
    PRO_LAB("Pro Tools"),
    SENSORS_FIELD("Sensors & Ruler"),
    MEDIA_EVERYDAY("Media & Audio"),
    NET_SECURITY("SSL, JWT & HTTP"),
    DEV_PRODUCTIVITY("Time, Diff & Focus"),
    DEV_PRO("Cron, IDs & Base"),
    PORTS_MUSIC_FUN("Ports, Tuner, PDF & Dice")
}

data class ToolsUiState(
    val selectedCategory: ToolCategoryFilter = ToolCategoryFilter.ALL,
    val torchSupported: Boolean = false,
    val torchMode: TorchMode = TorchMode.OFF,
    val strobeIntervalMs: Long = 180L,
    val pitchDeg: Float = 0f,
    val rollDeg: Float = 0f,
    val compassAzimuthDeg: Float = 0f,
    val compassUnwrappedDeg: Float = 0f,
    val compassAccuracy: Int = SensorManager.SENSOR_STATUS_ACCURACY_HIGH,
    val compassSensorSource: String = "Initializing",
    val compassSensorMode: CompassSensorMode = CompassSensorMode.AUTO,
    val compassFieldUt: Float = 0f,
    val compassHasInterference: Boolean = false,
    val compassNeedsCalibration: Boolean = false,
    val hasCompassSensor: Boolean = false,
    val hasMagnetometer: Boolean = false,
    val gpsActive: Boolean = false,
    val gpsLatitude: Double? = null,
    val gpsLongitude: Double? = null,
    val gpsAltitudeM: Double? = null,
    val gpsSpeedKmh: Float? = null,
    val gpsAccuracyM: Float? = null,
    val gpsError: String? = null,
    val isDbMeterRunning: Boolean = false,
    val currentDb: Float = 0f,
    val peakDb: Float = 0f,
    val dbError: String? = null,
    val isTonePlaying: Boolean = false,
    val toneFrequencyHz: Float = 440f,
    val stopwatchRunning: Boolean = false,
    val stopwatchElapsedMs: Long = 0L,
    val stopwatchLaps: List<Long> = emptyList(),
    val unitCategory: UnitCategory = UnitCategory.DATA_SIZE,
    val unitInputValue: String = "1024",
    val fromUnitIndex: Int = 2,
    val toUnitIndex: Int = 3,
    val convertedOutput: String = "1.0000 GB"
)

class ToolsViewModel(application: Application) : AndroidViewModel(application), SensorEventListener {

    private val cameraManager = application.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    private val sensorManager = application.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val displayManager = application.getSystemService(DisplayManager::class.java)
    private val rotationVectorSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val geoRotationVectorSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR)
    private val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val magnetometer = sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
    private val fusedLocationClient = LocationServices.getFusedLocationProviderClient(application)

    private val decibelEngine = DecibelMeterEngine()
    private val toneEngine = ToneGeneratorEngine()

    private val accelValues = FloatArray(3)
    private val magnetValues = FloatArray(3)
    private val rotMatrix = FloatArray(9)
    private val incMatrix = FloatArray(9)
    private val remappedMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)
    private var hasAccel = false
    private var hasMag = false
    private var hasActiveFusionReading = false
    private var lastFusionElapsedMs = 0L
    private var wasUpright = false
    private var sensorInitializedAzimuth = false

    private val rearFlashCameraId: String? = runCatching {
        cameraManager?.cameraIdList?.firstOrNull { id ->
            val chars = cameraManager.getCameraCharacteristics(id)
            chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        } ?: cameraManager?.cameraIdList?.firstOrNull { id ->
            cameraManager.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
    }.getOrNull()

    private val _uiState = MutableStateFlow(
        ToolsUiState(
            torchSupported = rearFlashCameraId != null,
            hasMagnetometer = magnetometer != null,
            hasCompassSensor = rotationVectorSensor != null || geoRotationVectorSensor != null || (accelerometer != null && magnetometer != null),
            compassSensorSource = when {
                rotationVectorSensor != null -> "Rotation Vector"
                geoRotationVectorSensor != null -> "Geo Fusion"
                accelerometer != null && magnetometer != null -> "Mag + Accel"
                else -> "Unavailable"
            }
        )
    )
    val uiState: StateFlow<ToolsUiState> = _uiState.asStateFlow()

    private var torchJob: Job? = null
    private var stopwatchJob: Job? = null
    private var stopwatchAccumulatedMs = 0L
    private var stopwatchStartElapsed = 0L

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val loc = result.lastLocation ?: return
            _uiState.value = _uiState.value.copy(
                gpsLatitude = loc.latitude,
                gpsLongitude = loc.longitude,
                gpsAltitudeM = if (loc.hasAltitude()) loc.altitude else null,
                gpsSpeedKmh = if (loc.hasSpeed()) loc.speed * 3.6f else 0f,
                gpsAccuracyM = if (loc.hasAccuracy()) loc.accuracy else null,
                gpsError = null
            )
        }
    }

    init {
        recomputeUnitConversion()
    }

    fun selectCategory(category: ToolCategoryFilter) {
        _uiState.value = _uiState.value.copy(selectedCategory = category)
    }

    fun setCompassSensorMode(mode: CompassSensorMode) {
        sensorInitializedAzimuth = false
        hasActiveFusionReading = false
        lastFusionElapsedMs = 0L
        _uiState.value = _uiState.value.copy(compassSensorMode = mode)
        // Re-apply immediately if we already have cached accel + mag readings
        if (mode == CompassSensorMode.MAG_ACCEL && hasAccel && hasMag) {
            computeFallbackCompass()
        }
    }

    fun recalibrateCompass() {
        hasAccel = false
        hasMag = false
        hasActiveFusionReading = false
        lastFusionElapsedMs = 0L
        wasUpright = false
        sensorInitializedAzimuth = false
        stopMotionSensors()
        startMotionSensors()
    }

    fun startMotionSensors() {
        val sm = sensorManager ?: return
        hasActiveFusionReading = false
        lastFusionElapsedMs = 0L
        sensorInitializedAzimuth = false
        wasUpright = false
        sm.unregisterListener(this)
        // Register at GAME rate for fluid compass & level response
        accelerometer?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        magnetometer?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        rotationVectorSensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        geoRotationVectorSensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    fun stopMotionSensors() {
        sensorManager?.unregisterListener(this)
        hasActiveFusionReading = false
        lastFusionElapsedMs = 0L
    }

    private fun currentDisplayRotation(): Int =
        displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0

    private fun isFusionFresh(): Boolean {
        if (!hasActiveFusionReading) return false
        return SystemClock.elapsedRealtime() - lastFusionElapsedMs <= 1_200L
    }

    private fun updateCompassAzimuth(rawAzimuthDeg: Float, sourceLabel: String) {
        val prev = _uiState.value
        val nextAzimuth = if (!sensorInitializedAzimuth) {
            sensorInitializedAzimuth = true
            CompassMath.normalizeAzimuth(rawAzimuthDeg)
        } else {
            CompassMath.smoothAzimuth(prev.compassAzimuthDeg, rawAzimuthDeg, alpha = 0.25f)
        }
        val unwrapped = CompassMath.unwrapAngle(prev.compassUnwrappedDeg, nextAzimuth)
        _uiState.value = prev.copy(
            compassAzimuthDeg = nextAzimuth,
            compassUnwrappedDeg = unwrapped,
            compassSensorSource = sourceLabel
        )
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR,
            Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR -> {
                val mode = _uiState.value.compassSensorMode
                if (mode == CompassSensorMode.MAG_ACCEL) return
                // Prefer full Rotation Vector over Geo Fusion when both are present
                if (event.sensor.type == Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR &&
                    rotationVectorSensor != null &&
                    isFusionFresh() &&
                    _uiState.value.compassSensorSource == "Rotation Vector"
                ) {
                    return
                }
                val ok = runCatching {
                    SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                }.isSuccess
                if (ok) {
                    wasUpright = CompassMath.isHeldUpright(rotMatrix, wasUpright)
                    val az = CompassMath.computeAzimuthFromRotationMatrix(
                        rotationMatrix = rotMatrix,
                        displayRotation = currentDisplayRotation(),
                        remappedOut = remappedMatrix,
                        orientationOut = orientationAngles,
                        heldUpright = wasUpright
                    )
                    hasActiveFusionReading = true
                    lastFusionElapsedMs = SystemClock.elapsedRealtime()
                    val src = if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
                        "Rotation Vector"
                    } else {
                        "Geo Fusion"
                    }
                    updateCompassAzimuth(az, src)
                }
            }
            Sensor.TYPE_ACCELEROMETER -> {
                if (!hasAccel) {
                    System.arraycopy(event.values, 0, accelValues, 0, 3)
                    hasAccel = true
                } else {
                    // Low-pass filter stabilizes both spirit level and mag+accel fallback
                    val alpha = 0.22f
                    accelValues[0] += alpha * (event.values[0] - accelValues[0])
                    accelValues[1] += alpha * (event.values[1] - accelValues[1])
                    accelValues[2] += alpha * (event.values[2] - accelValues[2])
                }
                val ax = accelValues[0]
                val ay = accelValues[1]
                val az = accelValues[2]
                val roll = Math.toDegrees(atan2(-ax.toDouble(), sqrt((ay * ay + az * az).toDouble()))).toFloat()
                val pitch = Math.toDegrees(atan2(ay.toDouble(), az.toDouble())).toFloat()
                val prev = _uiState.value
                _uiState.value = prev.copy(
                    rollDeg = prev.rollDeg * 0.72f + roll * 0.28f,
                    pitchDeg = prev.pitchDeg * 0.72f + pitch * 0.28f
                )
                val useMagAccel = prev.compassSensorMode == CompassSensorMode.MAG_ACCEL ||
                    (prev.compassSensorMode == CompassSensorMode.AUTO && !isFusionFresh())
                if (useMagAccel && hasMag) {
                    computeFallbackCompass()
                }
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                if (!hasMag) {
                    System.arraycopy(event.values, 0, magnetValues, 0, 3)
                    hasMag = true
                } else {
                    val alpha = 0.22f
                    magnetValues[0] += alpha * (event.values[0] - magnetValues[0])
                    magnetValues[1] += alpha * (event.values[1] - magnetValues[1])
                    magnetValues[2] += alpha * (event.values[2] - magnetValues[2])
                }
                val fieldUt = CompassMath.magneticFieldStrengthUt(
                    event.values[0], event.values[1], event.values[2]
                )
                val interference = CompassMath.hasMagneticInterference(fieldUt)
                val prev = _uiState.value
                _uiState.value = prev.copy(
                    compassFieldUt = fieldUt,
                    compassHasInterference = interference
                )
                val useMagAccel = prev.compassSensorMode == CompassSensorMode.MAG_ACCEL ||
                    (prev.compassSensorMode == CompassSensorMode.AUTO && !isFusionFresh())
                if (useMagAccel && hasAccel) {
                    computeFallbackCompass()
                }
            }
        }
    }

    private fun computeFallbackCompass() {
        if (SensorManager.getRotationMatrix(rotMatrix, incMatrix, accelValues, magnetValues)) {
            wasUpright = CompassMath.isHeldUpright(rotMatrix, wasUpright)
            val az = CompassMath.computeAzimuthFromRotationMatrix(
                rotationMatrix = rotMatrix,
                displayRotation = currentDisplayRotation(),
                remappedOut = remappedMatrix,
                orientationOut = orientationAngles,
                heldUpright = wasUpright
            )
            updateCompassAzimuth(az, "Mag + Accel")
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        val type = sensor?.type ?: return
        if (type == Sensor.TYPE_MAGNETIC_FIELD ||
            type == Sensor.TYPE_ROTATION_VECTOR ||
            type == Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR
        ) {
            _uiState.value = _uiState.value.copy(
                compassAccuracy = accuracy,
                compassNeedsCalibration = accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun startGpsUpdates() {
        runCatching {
            val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1500L)
                .setMinUpdateIntervalMillis(800L)
                .build()
            fusedLocationClient.requestLocationUpdates(req, locationCallback, Looper.getMainLooper())
            _uiState.value = _uiState.value.copy(gpsActive = true, gpsError = null)
        }.onFailure { err ->
            _uiState.value = _uiState.value.copy(
                gpsActive = false,
                gpsError = err.localizedMessage ?: "GPS unavailable"
            )
        }
    }

    fun stopGpsUpdates() {
        runCatching { fusedLocationClient.removeLocationUpdates(locationCallback) }
        _uiState.value = _uiState.value.copy(gpsActive = false)
    }

    fun startDecibelMeter() {
        _uiState.value = _uiState.value.copy(isDbMeterRunning = true, dbError = null, peakDb = 0f)
        decibelEngine.start(
            scope = viewModelScope,
            onReading = { db ->
                val prev = _uiState.value
                val smoothed = if (prev.currentDb <= 0f) db else prev.currentDb * 0.65f + db * 0.35f
                _uiState.value = prev.copy(
                    currentDb = smoothed,
                    peakDb = maxOf(prev.peakDb, smoothed)
                )
            },
            onError = { msg ->
                _uiState.value = _uiState.value.copy(isDbMeterRunning = false, dbError = msg)
            }
        )
    }

    fun stopDecibelMeter() {
        decibelEngine.stop()
        _uiState.value = _uiState.value.copy(isDbMeterRunning = false)
    }

    fun toggleToneGenerator() {
        if (_uiState.value.isTonePlaying) {
            toneEngine.stop()
            _uiState.value = _uiState.value.copy(isTonePlaying = false)
        } else {
            toneEngine.start(viewModelScope, _uiState.value.toneFrequencyHz)
            _uiState.value = _uiState.value.copy(isTonePlaying = true)
        }
    }

    fun updateToneFrequency(hz: Float) {
        val clamped = hz.coerceIn(60f, 16000f)
        _uiState.value = _uiState.value.copy(toneFrequencyHz = clamped)
        toneEngine.updateFrequency(clamped)
    }

    fun toggleStopwatch() {
        if (_uiState.value.stopwatchRunning) {
            stopwatchJob?.cancel()
            stopwatchAccumulatedMs += (SystemClock.elapsedRealtime() - stopwatchStartElapsed).coerceAtLeast(0L)
            _uiState.value = _uiState.value.copy(
                stopwatchRunning = false,
                stopwatchElapsedMs = stopwatchAccumulatedMs
            )
        } else {
            stopwatchStartElapsed = SystemClock.elapsedRealtime()
            _uiState.value = _uiState.value.copy(stopwatchRunning = true)
            stopwatchJob = viewModelScope.launch {
                while (isActive) {
                    val elapsed = stopwatchAccumulatedMs + (SystemClock.elapsedRealtime() - stopwatchStartElapsed)
                    _uiState.value = _uiState.value.copy(stopwatchElapsedMs = elapsed)
                    delay(35L)
                }
            }
        }
    }

    fun lapStopwatch() {
        if (!_uiState.value.stopwatchRunning) return
        val current = _uiState.value.stopwatchElapsedMs
        _uiState.value = _uiState.value.copy(
            stopwatchLaps = (listOf(current) + _uiState.value.stopwatchLaps).take(12)
        )
    }

    fun resetStopwatch() {
        stopwatchJob?.cancel()
        stopwatchAccumulatedMs = 0L
        _uiState.value = _uiState.value.copy(
            stopwatchRunning = false,
            stopwatchElapsedMs = 0L,
            stopwatchLaps = emptyList()
        )
    }

    fun setTorchMode(mode: TorchMode) {
        torchJob?.cancel()
        torchJob = null
        _uiState.value = _uiState.value.copy(torchMode = mode)
        val camId = rearFlashCameraId ?: return
        when (mode) {
            TorchMode.OFF -> setHardwareTorch(camId, false)
            TorchMode.STEADY -> setHardwareTorch(camId, true)
            TorchMode.STROBE -> {
                torchJob = viewModelScope.launch {
                    var on = true
                    while (isActive) {
                        setHardwareTorch(camId, on)
                        on = !on
                        delay(_uiState.value.strobeIntervalMs)
                    }
                }
            }
            TorchMode.SOS -> {
                torchJob = viewModelScope.launch {
                    val unit = 160L
                    val pattern = listOf(unit, unit, unit, unit * 3, unit * 3, unit * 3, unit, unit, unit)
                    while (isActive) {
                        for ((idx, onDur) in pattern.withIndex()) {
                            setHardwareTorch(camId, true)
                            delay(onDur)
                            setHardwareTorch(camId, false)
                            delay(if (idx == 2 || idx == 5) unit * 3 else unit)
                        }
                        delay(unit * 6)
                    }
                }
            }
        }
    }

    fun updateStrobeSpeed(intervalMs: Long) {
        _uiState.value = _uiState.value.copy(strobeIntervalMs = intervalMs.coerceIn(60L, 600L))
    }

    private fun setHardwareTorch(cameraId: String, enabled: Boolean) {
        runCatching { cameraManager?.setTorchMode(cameraId, enabled) }
    }

    fun selectUnitCategory(category: UnitCategory) {
        _uiState.value = _uiState.value.copy(
            unitCategory = category,
            fromUnitIndex = 0,
            toUnitIndex = 1.coerceAtMost(category.units.lastIndex)
        )
        recomputeUnitConversion()
    }

    fun updateUnitInput(value: String) {
        _uiState.value = _uiState.value.copy(unitInputValue = value)
        recomputeUnitConversion()
    }

    fun selectFromUnit(index: Int) {
        _uiState.value = _uiState.value.copy(fromUnitIndex = index)
        recomputeUnitConversion()
    }

    fun selectToUnit(index: Int) {
        _uiState.value = _uiState.value.copy(toUnitIndex = index)
        recomputeUnitConversion()
    }

    fun swapUnits() {
        val st = _uiState.value
        _uiState.value = st.copy(fromUnitIndex = st.toUnitIndex, toUnitIndex = st.fromUnitIndex)
        recomputeUnitConversion()
    }

    private fun recomputeUnitConversion() {
        val st = _uiState.value
        val num = st.unitInputValue.toDoubleOrNull()
        if (num == null) {
            _uiState.value = st.copy(convertedOutput = "—")
            return
        }
        val toLabel = st.unitCategory.units[st.toUnitIndex]
        val result = when (st.unitCategory) {
            UnitCategory.DATA_SIZE -> {
                val factors = doubleArrayOf(1.0, 1024.0, 1024.0 * 1024, 1024.0 * 1024 * 1024, 1024.0 * 1024 * 1024 * 1024)
                num * factors[st.fromUnitIndex] / factors[st.toUnitIndex]
            }
            UnitCategory.BANDWIDTH -> {
                val toMbps = doubleArrayOf(1.0, 8.0, 1000.0, 0.001)
                num * toMbps[st.fromUnitIndex] / toMbps[st.toUnitIndex]
            }
            UnitCategory.TEMPERATURE -> {
                val celsius = when (st.fromUnitIndex) {
                    0 -> num
                    1 -> (num - 32.0) * 5.0 / 9.0
                    else -> num - 273.15
                }
                when (st.toUnitIndex) {
                    0 -> celsius
                    1 -> celsius * 9.0 / 5.0 + 32.0
                    else -> celsius + 273.15
                }
            }
            UnitCategory.LENGTH -> {
                val toMeter = doubleArrayOf(0.001, 0.01, 1.0, 1000.0, 0.0254, 0.3048)
                num * toMeter[st.fromUnitIndex] / toMeter[st.toUnitIndex]
            }
        }
        val formatted = if (abs(result) >= 1000.0 || (abs(result) < 0.0001 && result != 0.0)) {
            String.format(Locale.US, "%.4g %s", result, toLabel)
        } else {
            String.format(Locale.US, "%.4f %s", result, toLabel)
        }
        _uiState.value = _uiState.value.copy(convertedOutput = formatted)
    }

    override fun onCleared() {
        super.onCleared()
        torchJob?.cancel()
        stopwatchJob?.cancel()
        decibelEngine.stop()
        toneEngine.stop()
        stopGpsUpdates()
        rearFlashCameraId?.let { setHardwareTorch(it, false) }
        stopMotionSensors()
    }
}
