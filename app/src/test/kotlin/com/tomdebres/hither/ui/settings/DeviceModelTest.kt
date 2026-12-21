package com.tomdebres.hither.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Test

/** What Report a Problem calls the device: the maker and the model, the maker once. */
class DeviceModelTest {
    @Test
    fun theMakerIsSaidOnce() {
        assertEquals("NVIDIA SHIELD Android TV", deviceModel("NVIDIA", "SHIELD Android TV"))
        assertEquals("Amazon AFTMM", deviceModel("Amazon", "AFTMM"))
        assertEquals("Chromecast HD", deviceModel("chromecast", "Chromecast HD"))
    }
}
