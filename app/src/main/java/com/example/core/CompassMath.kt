package com.example.core

import android.hardware.SensorManager
import android.view.Surface

object CompassMath {

    fun normalizeAzimuth(deg: Float): Float {
        if (!deg.isFinite()) return 0f
        val mod = deg % 360f
        return if (mod < 0f) mod + 360f else mod
    }

    fun shortestAngleDelta(fromDeg: Float, toDeg: Float): Float {
        val diff = ((toDeg - fromDeg) % 360f + 540f) % 360f - 180f
        return diff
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

    /**
     * Remaps a 3x3 rotation matrix to match the device display orientation and
     * gracefully switches to upright (AXIS_X, AXIS_Z) when held vertically so the
     * heading stays responsive instead of locking near 90° pitch.
     */
    fun computeAzimuthFromRotationMatrix(
        rotationMatrix: FloatArray,
        displayRotation: Int,
        remappedOut: FloatArray = FloatArray(9),
        orientationOut: FloatArray = FloatArray(3)
    ): Float {
        val worldAxisX: Int
        val worldAxisY: Int
        // rotationMatrix[8] is cos(tilt from flat). Below ~0.55 (~56° tilted upright),
        // remap Y to Z so pointing the phone forward tracks compass heading reliably.
        val isHeldUpright = kotlin.math.abs(rotationMatrix[8]) < 0.55f

        if (isHeldUpright) {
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
