package com.lukedesando.spotifyyoutubemusiclinker

import org.junit.Assert.*
import org.junit.Test
import java.net.URI

class ReleasesTest {
    @Test fun sortsNumericallyAndSkipsDraftsPreviewsAndUnrelatedAssets() {
        val data = """[
            {"tag_name":"android-0.1.9","assets":[{"name":"converter.apk"}]},
            {"tag_name":"android-0.1.11","draft":true,"assets":[{"name":"converter.apk"}]},
            {"tag_name":"android-0.1.12","prerelease":true,"assets":[{"name":"converter.apk"}]},
            {"tag_name":"android-0.1.13","assets":[{"name":"wrong.apk"}]},
            {"tag_name":"other"},
            {"tag_name":"android-0.1.10","body":"Fix retry","assets":[
              {"name":"converter.apk","browser_download_url":"https://other.test","digest":"sha256:123"}]}
        ]"""
        val releases = parseReleases(data)
        assertEquals(listOf(10, 9), releases.map { it.number })
        assertEquals("Fix retry", releases.first().notes)
        assertTrue(parseReleases("[]").isEmpty())
    }

    @Test fun onlyShowsNotesForNewerReleases() {
        val releases = listOf(Release(18, "Remember themes"), Release(17, "Artist credits"))
        val summary = releaseSummary(releases, "0.1.17", 18)
        assertTrue(summary.contains("Latest v0.1.18"))
        assertTrue(summary.contains("Remember themes"))
        assertFalse(summary.contains("Artist credits"))
        assertTrue(summary.contains("doesn’t install"))
        assertEquals("Version 0.1.18 is up to date.", releaseSummary(releases, "0.1.18", 19))
        assertEquals("No published Android release yet.", releaseSummary(emptyList(), "0.1.17", 18))
    }

    @Test fun limitsPlainHttpToPrivateOverlayRange() {
        assertTrue(trustedTransport(URI("https://resolver.example")))
        assertTrue(trustedTransport(URI("http://100.64.0.1:8000")))
        assertTrue(trustedTransport(URI("http://100.127.255.255")))
        for (host in listOf("100.63.0.1", "100.128.0.1", "100.64.1.2.example", "example.org")) {
            assertFalse(trustedTransport(URI("http://$host")))
        }
    }
}
