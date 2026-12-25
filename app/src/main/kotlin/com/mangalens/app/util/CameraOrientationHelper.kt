package com.mangalens.app.util

import kotlin.math.abs

enum class DeviceOrientation(
    val surfaceRotation: Int,
    val iconRotationDegrees: Float,
    val isLandscape: Boolean,
    val centerSensorDegrees: Int,
) {
    PORTRAIT(surfaceRotation = 0, iconRotationDegrees = 0f, isLandscape = false, centerSensorDegrees = 0),
    LANDSCAPE_LEFT(surfaceRotation = 1, iconRotationDegrees = 90f, isLandscape = true, centerSensorDegrees = 270),
    PORTRAIT_REVERSE(surfaceRotation = 2, iconRotationDegrees = 180f, isLandscape = false, centerSensorDegrees = 180),
    LANDSCAPE_RIGHT(surfaceRotation = 3, iconRotationDegrees = -90f, isLandscape = true, centerSensorDegrees = 90),
}

object CameraOrientationHelper {

    fun resolveOrientation(
        sensorDegrees: Int,
        current: DeviceOrientation,
        hysteresisDegrees: Int = 15,
    ): DeviceOrientation {
        if (sensorDegrees < 0) return current
        val normalized = ((sensorDegrees % 360) + 360) % 360
        val currentDist = angularDistance(normalized, current.centerSensorDegrees)
        if (currentDist <= 45 + hysteresisDegrees) {
            return current
        }
        return DeviceOrientation.entries.minByOrNull { angularDistance(normalized, it.centerSensorDegrees) }
            ?: current
    }

    private fun angularDistance(a: Int, b: Int): Int {
        val diff = abs(a - b) % 360
        return minOf(diff, 360 - diff)
    }
}
