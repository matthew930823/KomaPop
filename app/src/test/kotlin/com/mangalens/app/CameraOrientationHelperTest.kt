package com.mangalens.app

import com.mangalens.app.util.CameraOrientationHelper
import com.mangalens.app.util.DeviceOrientation
import org.junit.Assert.assertEquals
import org.junit.Test

class CameraOrientationHelperTest {

    @Test
    fun resolvesAllFourCardinalOrientations() {
        assertEquals(DeviceOrientation.PORTRAIT, CameraOrientationHelper.resolveOrientation(0, DeviceOrientation.LANDSCAPE_LEFT))
        assertEquals(DeviceOrientation.LANDSCAPE_RIGHT, CameraOrientationHelper.resolveOrientation(90, DeviceOrientation.PORTRAIT))
        assertEquals(DeviceOrientation.PORTRAIT_REVERSE, CameraOrientationHelper.resolveOrientation(180, DeviceOrientation.PORTRAIT))
        assertEquals(DeviceOrientation.LANDSCAPE_LEFT, CameraOrientationHelper.resolveOrientation(270, DeviceOrientation.PORTRAIT))
    }

    @Test
    fun ignoresUnknownAndAppliesHysteresisToPreventJitter() {
        assertEquals(DeviceOrientation.PORTRAIT, CameraOrientationHelper.resolveOrientation(-1, DeviceOrientation.PORTRAIT))
        // At 48° (within 45° + 15° = 60° hysteresis), stay in PORTRAIT
        assertEquals(DeviceOrientation.PORTRAIT, CameraOrientationHelper.resolveOrientation(48, DeviceOrientation.PORTRAIT))
        // At 70° (past 60°), switch cleanly to LANDSCAPE_RIGHT
        assertEquals(DeviceOrientation.LANDSCAPE_RIGHT, CameraOrientationHelper.resolveOrientation(70, DeviceOrientation.PORTRAIT))
        // From LANDSCAPE_LEFT (270°), staying at 220° (diff 50° <= 60°) holds orientation
        assertEquals(DeviceOrientation.LANDSCAPE_LEFT, CameraOrientationHelper.resolveOrientation(220, DeviceOrientation.LANDSCAPE_LEFT))
    }
}
