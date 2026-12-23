package com.example.core

import android.hardware.SensorManager
import android.view.Surface
import kotlin.math.abs
import kotlin.math.sqrt

enum class CompassSensorMode(val label: String) {
    AUTO("Auto"),
    ROTATION_VECTOR("Fusion"),
    MAG_ACCEL("Mag+Accel")
}

object CompassMath {

    fun normalizeAzimuth(deg: Float): Float {
        if (!deg.isFinite()) return 0f
        val mod = deg % 360f
        return if (mod < 0f) mod + 360f else mod
    }

    fun shortestAngleDelta(fromDeg: Float, toDeg: Float): Float {
        return ((toDeg - fromDeg) % 360f + 540f) % 360f - 180f
    }

    fun smoothAzimuth(prevDeg: Float, nextDeg: Float, alpha: Float = 0.22f): Float {
        val a = alpha.coerceIn(0.01f, 1f)
        val delta = shortestAngleDelta(prevDeg, nextDeg)
        return normalizeAzimuth(prevDeg + delta * a)
    }

    fun unwrapAngle(currentUnwrapped: Float, targetNormalized: Float): Float {
        val currentNorm = normalizeAzimuth(currentUnwrapped)
        val delta = shortestAngleDelta(currentNorm, targetNormalized)
        return currentUnwrapped + delta
    }

    fun cardinalDirection(azimuthDeg: Float): String {
        val norm = normalizeAzimuth(azimuthDeg)
        return when (((norm + 22.5f) % 360f).toInt() / 45) {
            0 -> "N"
            1 -> "NE"
            2 -> "E"
            3 -> "SE"
            4 -> "S"
            5 -> "SW"
            6 -> "W"
            else -> "NW"
        }
    }

    fun accuracyLabel(accuracy: Int): String = when (accuracy) {
        SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> "High"
        SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> "Medium"
        SensorManager.SENSOR_STATUS_ACCURACY_LOW -> "Low"
        SensorManager.SENSOR_STATUS_UNRELIABLE -> "Calibrate"
        else -> "Waiting"
    }

    fun magneticFieldStrengthUt(x: Float, y: Float, z: Float): Float {
        if (!x.isFinite() || !y.isFinite() || !z.isFinite()) return 0f
        return sqrt(x * x + y * y + z * z)
    }

    /**
     * Earth's natural geomagnetic field is roughly 25–65 µT.
     * Readings far outside this range indicate magnets, cases, or electronics nearby.
     */
    fun hasMagneticInterference(fieldUt: Float): Boolean {
        if (!fieldUt.isFinite() || fieldUt <= 0f) return false
        return fieldUt < 15f || fieldUt > 75f
    }

    /**
     * Hysteresis prevents rapid flipping between flat and upright mapping around ~55° tilt.
     */
    fun isHeldUpright(rotationMatrix: FloatArray, wasUpright: Boolean): Boolean {
        if (rotationMatrix.size < 9) return wasUpright
        val zComponent = abs(rotationMatrix[8])
        return if (wasUpright) zComponent < 0.62f else zComponent < 0.42f
    }

    /**
     * Remaps a 3x3 rotation matrix to match display orientation.
     * Flat mode tracks the top edge of the screen; upright mode tracks the back of the phone
     * (-Z) so aiming toward a landmark reads its true heading instead of 180° inverted.
     */
    fun computeAzimuthFromRotationMatrix(
        rotationMatrix: FloatArray,
        displayRotation: Int,
        remappedOut: FloatArray = FloatArray(9),
        orientationOut: FloatArray = FloatArray(3),
        heldUpright: Boolean = isHeldUpright(rotationMatrix, wasUpright = false)
    ): Float {
        val worldAxisX: Int
        val worldAxisY: Int

        if (heldUpright) {
            when (displayRotation) {
                Surface.ROTATION_90 -> {
                    worldAxisX = SensorManager.AXIS_Z
                    worldAxisY = SensorManager.AXIS_MINUS_X
                }
                Surface.ROTATION_180 -> {
                    worldAxisX = SensorManager.AXIS_MINUS_X
                    worldAxisY = SensorManager.AXIS_MINUS_Z
                }
                Surface.ROTATION_270 -> {
                    worldAxisX = SensorManager.AXIS_MINUS_Z
                    worldAxisY = SensorManager.AXIS_X
                }
                else -> {
                    worldAxisX = SensorManager.AXIS_X
                    worldAxisY = SensorManager.AXIS_Z
                }
            }
        } else {
            when (displayRotation) {
                Surface.ROTATION_90 -> {
                    worldAxisX = SensorManager.AXIS_Y
                    worldAxisY = SensorManager.AXIS_MINUS_X
                }
                Surface.ROTATION_180 -> {
                    worldAxisX = SensorManager.AXIS_MINUS_X
                    worldAxisY = SensorManager.AXIS_MINUS_Y
                }
                Surface.ROTATION_270 -> {
                    worldAxisX = SensorManager.AXIS_MINUS_Y
                    worldAxisY = SensorManager.AXIS_X
                }
                else -> {
                    worldAxisX = SensorManager.AXIS_X
                    worldAxisY = SensorManager.AXIS_Y
                }
            }
        }

        val ok = SensorManager.remapCoordinateSystem(rotationMatrix, worldAxisX, worldAxisY, remappedOut)
        val matrix = if (ok) remappedOut else rotationMatrix
        SensorManager.getOrientation(matrix, orientationOut)
        return normalizeAzimuth(Math.toDegrees(orientationOut[0].toDouble()).toFloat())
    }
}
