package com.example.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaIntegrationTest {
    @Test
    fun acceptsEmptyOptionalLink() {
        assertEquals("", normalizeMediaLink("  "))
    }

    @Test
    fun acceptsHttpsAndSpotifyLinks() {
        assertEquals(
            "https://example.com/audio",
            normalizeMediaLink("https://example.com/audio"),
        )
        assertEquals(
            "spotify:playlist:37i9dQZF1DXcBWIGoYBM5M",
            normalizeMediaLink("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M"),
        )
    }

    @Test
    fun rejectsUnsafeAndMalformedLinkSchemes() {
        listOf(
            "http://example.com/audio",
            "intent://example.com/audio",
            "file:///tmp/audio",
            "content://example/audio",
            "javascript:alert(1)",
            "spotify://playlist/37i9dQZF1DXcBWIGoYBM5M",
            "https://user@example.com/audio",
        ).forEach { assertNull(normalizeMediaLink(it)) }
    }
}
