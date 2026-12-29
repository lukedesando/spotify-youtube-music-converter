package com.lukedesando.spotifyyoutubemusiclinker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class GalleryThemeTest {
    @Test
    fun cyclesInGalleryOrderAndWrapsBothWays() {
        val expected = listOf(
            "DUSK", "PRINT", "NEON", "INDIGO", "FOG", "ANDES", "ALMOND", "WHEAT", "RHONE",
        )
        var current = GalleryTheme.DUSK
        for (name in expected) {
            assertEquals(name, current.name)
            assertEquals(current, current.step(false).step(true))
            current = current.step(false)
        }
        assertEquals(GalleryTheme.DUSK, current)
        assertEquals(GalleryTheme.RHONE, current.step(true))
    }

    @Test
    fun restoredThemesUseTheSavedNameOrDefaultToDusk() {
        for (theme in GalleryTheme.entries) assertEquals(theme, GalleryTheme.restore(theme.name))
        assertEquals(GalleryTheme.DUSK, GalleryTheme.restore(null))
        assertEquals(GalleryTheme.DUSK, GalleryTheme.restore("unknown"))
        assertEquals(GalleryTheme.DUSK, GalleryTheme.restore("IVY"))
    }

    @Test
    fun eachSceneHasAnArtistAndSource() {
        for (theme in GalleryTheme.entries) {
            assertTrue(theme.name, theme.artist.isNotBlank())
            assertTrue(theme.name, theme.source.isNotBlank())
        }
    }

    @Test
    fun vanGoghArtIsUncroppedAndCredited() {
        for (theme in listOf(GalleryTheme.ALMOND, GalleryTheme.WHEAT, GalleryTheme.RHONE)) {
            assertEquals("Vincent van Gogh", theme.artist)
            assertTrue(theme.name, theme.showFullArtwork)
        }
        assertTrue(GalleryTheme.RHONE.source.contains("Paul Hermans"))
    }

    @Test
    fun textIsReadableOnEachSurface() {
        for (theme in GalleryTheme.entries) {
            checkContrast(theme.ink, theme.background, theme)
            checkContrast(theme.ink, theme.frame, theme)
            checkContrast(theme.muted, theme.frame, theme)
            checkContrast(theme.accent, theme.background, theme)
            checkContrast(theme.accent, theme.frame, theme)
        }
    }

    private fun checkContrast(a: Int, b: Int, theme: GalleryTheme) {
        val x = luminance(a) + 0.05
        val y = luminance(b) + 0.05
        assertTrue(theme.name, maxOf(x, y) / minOf(x, y) >= 4.5)
    }

    private fun luminance(rgb: Int): Double {
        fun channel(shift: Int): Double {
            val c = ((rgb shr shift) and 255) / 255.0
            return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }
}
