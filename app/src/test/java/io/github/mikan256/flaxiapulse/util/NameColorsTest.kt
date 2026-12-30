package io.github.mikan256.flaxiapulse.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NameColorsTest {
    @Test
    fun paletteHasTwelveExactColorsInOrder() {
        assertEquals(12, NAME_COLOR_PALETTE.size)
        assertEquals(
            listOf(
                "#ef4444",
                "#f97316",
                "#f59e0b",
                "#84cc16",
                "#22c55e",
                "#10b981",
                "#14b8a6",
                "#06b6d4",
                "#3b82f6",
                "#6366f1",
                "#8b5cf6",
                "#ec4899",
            ),
            NAME_COLOR_PALETTE,
        )
    }

    @Test
    fun normalizesPaletteColors() {
        assertEquals("#22c55e", normalizeNameColor("#22C55E"))
        assertEquals("#ef4444", normalizeNameColor("  #EF4444  "))
        assertEquals("#ec4899", normalizeNameColor("#ec4899"))
    }

    @Test
    fun rejectsInvalidOrMissingColors() {
        assertNull(normalizeNameColor(null))
        assertNull(normalizeNameColor(""))
        assertNull(normalizeNameColor("   "))
        assertNull(normalizeNameColor("#ffffff"))
        assertNull(normalizeNameColor("22c55e"))
        assertNull(normalizeNameColor("#22c55e80"))
    }
}
