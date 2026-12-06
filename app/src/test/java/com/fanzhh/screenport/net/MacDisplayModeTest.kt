package com.fanzhh.screenport.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException

class MacDisplayModeTest {
    private val displayId = "B3487EF2-9C28-4A63-A71A-A4A6B607C962"
    private val listing = """
        Persistent screen id: $displayId
        Rotation: 90
        Resolutions for rotation 90:
          mode 0: res:1920x1080 hz:60 color_depth:8 <-- current mode
          mode 1: res:1280x720 hz:60 color_depth:8
          mode 2: res:720x1280 hz:60 color_depth:8
    """.trimIndent()

    @Test fun choosesSupportedPortraitModeAndPreservesMacDisplayRotation() {
        assertEquals(
            MacDisplayAdjustment(displayId, "90", originalMode = 0, targetMode = 2),
            selectMacDisplayMode(listing, 720, 1440),
        )
    }

    @Test fun skipsModeChangeWhenCurrentResolutionIsBest() {
        assertNull(selectMacDisplayMode(listing, 1920, 1080))
    }

    @Test(expected = IOException::class)
    fun refusesToChangeDisplayLayoutWithMultipleDisplays() {
        selectMacDisplayMode("$listing\n\n$listing", 720, 1440)
    }
}
