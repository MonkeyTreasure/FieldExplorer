package com.fieldexplorer.storage

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class PhotoWatermarkRendererTest {
    @Test
    fun `job title falls back to SMSE when blank`() {
        assertEquals("SMSE", PhotoWatermarkSpec.normalizeJobTitle(""))
        assertEquals("SMSE", PhotoWatermarkSpec.normalizeJobTitle("   "))
        assertEquals("Asisten Divisi", PhotoWatermarkSpec.normalizeJobTitle("Asisten Divisi"))
    }

    @Test
    fun `timestamp and coordinates follow watermark format`() {
        val capturedAt = Instant.parse("2026-02-18T03:28:41Z")

        assertEquals(
            "18.02.2026, 10.28.41",
            PhotoWatermarkSpec.formatTimestamp(capturedAt, ZoneId.of("Asia/Jakarta")),
        )
        assertEquals(
            "-2.83073° +104.38208°",
            PhotoWatermarkSpec.formatCoordinates(-2.83073 to 104.38208),
        )
        assertEquals("-", PhotoWatermarkSpec.formatCoordinates(null))
    }

    @Test
    fun `crop bounds keep landscape at four by three and portrait at three by four`() {
        assertEquals(
            CropBounds(left = 80, top = 0, width = 1280, height = 960),
            PhotoWatermarkSpec.computeCropBounds(width = 1440, height = 960),
        )
        assertEquals(
            CropBounds(left = 0, top = 160, width = 960, height = 1280),
            PhotoWatermarkSpec.computeCropBounds(width = 960, height = 1600),
        )
    }
}
