package com.fieldexplorer.ui.components

import android.view.Surface
import org.junit.Assert.assertEquals
import org.junit.Test

class FieldExplorerCameraCaptureOrientationTest {
    @Test
    fun `surface rotation maps to preview orientation`() {
        assertEquals(CameraFrameOrientation.PORTRAIT, Surface.ROTATION_0.toCameraFrameOrientation())
        assertEquals(CameraFrameOrientation.LANDSCAPE_RIGHT, Surface.ROTATION_90.toCameraFrameOrientation())
    }

    @Test
    fun `surface rotation maps to capture rotation degrees`() {
        assertEquals(0, Surface.ROTATION_0.toCaptureRotationDegrees())
        assertEquals(90, Surface.ROTATION_90.toCaptureRotationDegrees())
    }
}
