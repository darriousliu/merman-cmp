package io.merman

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SharedCommonTest {

    @Test
    fun example() {
        assertEquals(3, 1 + 2)
    }

    @Test
    fun showcasePresetsCoverAllThirtyFiveDrawListFamilies() {
        val ids = MERMAN_V1_SHOWCASE_PRESETS.map { it.id }
        assertEquals(ids.size, ids.toSet().size, "Preset IDs must be unique")

        val families = MERMAN_V1_SHOWCASE_PRESETS.map { it.family }.toSet()
        assertEquals(35, families.size, "Showcase presets must cover all 35 DrawList v1 families")
        assertTrue("json" in families)
        assertTrue(ids.contains("yaml"))
        assertTrue(ids.contains("c4-beta"))
        assertTrue(ids.contains("v014-shoal-curves"))
        assertTrue(ids.contains("v014-state-pseudostates"))
        assertTrue(ids.contains("v014-mindmap-bilateral"))
    }
}