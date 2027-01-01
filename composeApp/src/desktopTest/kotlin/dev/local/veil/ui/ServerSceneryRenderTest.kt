package dev.local.veil.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class ServerSceneryRenderTest {
    @Test fun rendersEverySceneryInDayAndNightModes() {
        for (scene in Scenery.entries) {
            for (night in listOf(false, true)) {
                val bmp = renderScenery(scene, night = night, width = 240, height = 120)
                assertEquals(240, bmp.width, "width mismatch for $scene (night=$night)")
                assertEquals(120, bmp.height, "height mismatch for $scene (night=$night)")
            }
        }
    }
}
