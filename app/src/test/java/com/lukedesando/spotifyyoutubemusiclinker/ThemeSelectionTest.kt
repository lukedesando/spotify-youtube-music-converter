package com.lukedesando.spotifyyoutubemusiclinker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeSelectionTest {
    private var saved: String? = null
    private fun open() = ThemeSelection({ saved }, { saved = it })

    @Test fun eachTapSurvivesReopeningInEitherDirection() {
        for (previous in listOf(false, true)) {
            for (theme in GalleryTheme.entries) {
                saved = theme.name
                val expected = theme.step(previous)
                assertEquals(expected, open().step(previous))
                assertEquals(expected.name, saved)
                assertEquals(expected, open().current)
            }
        }
    }

    @Test fun returningToAnOlderScreenUsesTheLastSharedSelection() {
        val launcher = open()
        val share = open()
        assertFalse(launcher.refresh())
        share.step(false)
        assertTrue(launcher.refresh())
        assertEquals(share.current, launcher.current)
        assertFalse(launcher.refresh())
    }

    @Test fun retiredAndMissingThemesFallBackWithoutRewritingThePreference() {
        assertEquals(GalleryTheme.DUSK, open().current)
        saved = "IVY"
        assertEquals(GalleryTheme.DUSK, open().current)
        assertEquals("IVY", saved)
    }
}
