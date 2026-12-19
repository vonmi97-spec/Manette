package com.vonmi.manetteconfig

import org.junit.Assert.assertEquals
import org.junit.Test

class LissageTest {
    @Test
    fun laMedianeEcarteUnPicIsole() {
        assertEquals(0.1f, medianeDe3(0.1f, 1.0f, 0.1f), 1e-6f)
        assertEquals(0.5f, medianeDe3(0.2f, 0.5f, 0.9f), 1e-6f)
        assertEquals(0.5f, medianeDe3(0.9f, 0.2f, 0.5f), 1e-6f)
    }

    @Test
    fun leLissageSansEffetRendLaValeurBrute() {
        assertEquals(0.8f, lisser(0.1f, 0.8f, 1f), 1e-6f)
        assertEquals(0.45f, lisser(0.1f, 0.8f, 0.5f), 1e-6f)
    }
}
