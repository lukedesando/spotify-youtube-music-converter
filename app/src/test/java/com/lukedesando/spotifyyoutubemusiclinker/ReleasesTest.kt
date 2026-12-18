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
        assertTrue(releases.first().url.endsWith("/android-0.1.10/converter.apk"))
        assertTrue(releases.first().url.startsWith("https://github.com/lukedesando/"))
        assertEquals("sha256:123", releases.first().digest)
        assertTrue(parseReleases("[]").isEmpty())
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
