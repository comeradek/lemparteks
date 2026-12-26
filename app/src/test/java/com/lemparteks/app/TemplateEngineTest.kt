package com.lemparteks.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplateEngineTest {

    @Test
    fun encodedEscapesSpecialChars() {
        assertEquals(
            "x?q=sepatu%20lari%20%26%20wanita%3F",
            TemplateEngine.fill("x?q={encoded}", "sepatu lari & wanita?")
        )
        assertEquals("a%2Bb%25c%23d", TemplateEngine.percentEncode("a+b%c#d"))
    }

    @Test
    fun encodedKeepsUnreservedAndEncodesUtf8() {
        assertEquals("abc-._~09", TemplateEngine.percentEncode("abc-._~09"))
        assertEquals("caf%C3%A9", TemplateEngine.percentEncode("café"))
    }

    @Test
    fun slugNormalizes() {
        assertEquals(
            "cafe-au-lait-2",
            TemplateEngine.fill("{slug}", "  Café   au lait!! 2 ")
        )
    }

    @Test
    fun otherPlaceholders() {
        assertEquals("Halo Dunia", TemplateEngine.fill("{query}", "  Halo Dunia "))
        assertEquals("halo dunia", TemplateEngine.fill("{lowercase}", "Halo Dunia"))
        assertEquals("HALO DUNIA", TemplateEngine.fill("{uppercase}", "Halo Dunia"))
        assertEquals("Halo", TemplateEngine.fill("{firstword}", "Halo Dunia"))
    }

    @Test
    fun repeatedAndCombinedPlaceholders() {
        assertEquals(
            "https://contoh.com/halo-dunia?q=halo%20dunia",
            TemplateEngine.fill(
                "https://contoh.com/{slug}?q={encoded}", "halo dunia"
            )
        )
    }

    @Test
    fun unknownPlaceholderRejected() {
        assertNotNull(TemplateEngine.validateTemplate("https://x.com/?q={tmdbId}"))
        assertNotNull(TemplateEngine.validateTemplate("https://x.com/?q={ query }"))
        assertNotNull(TemplateEngine.validateTemplate("https://x.com/?q={encoded"))
    }

    @Test
    fun blockedSchemesRejected() {
        assertNotNull(TemplateEngine.validateTemplate("intent://x#Intent;end"))
        assertNotNull(TemplateEngine.validateTemplate("file:///sdcard/rahasia.txt"))
        assertNotNull(TemplateEngine.validateTemplate("javascript:alert(1)"))
        assertNotNull(TemplateEngine.validateTemplate("content://com.contoh/data"))
    }

    @Test
    fun validTemplatesAccepted() {
        assertNull(
            TemplateEngine.validateTemplate("https://www.google.com/search?q={encoded}")
        )
        assertNull(TemplateEngine.validateTemplate("contohapp://search?q={encoded}"))
        assertNull(TemplateEngine.validateTemplate("https://shopee.co.id/search?keyword={encoded}"))
    }

    @Test
    fun spacesAndMissingSchemeRejected() {
        assertNotNull(TemplateEngine.validateTemplate("https://x.com/search?q={query} extra"))
        assertNotNull(TemplateEngine.validateTemplate("www.google.com/search?q={encoded}"))
        assertNotNull(TemplateEngine.validateTemplate(""))
    }

    @Test
    fun fallbackMustBeHttp() {
        assertNull(TemplateEngine.validateFallback(""))
        assertNull(TemplateEngine.validateFallback("https://contoh.com/?q={encoded}"))
        assertNotNull(TemplateEngine.validateFallback("contohapp://search?q={encoded}"))
    }

    @Test
    fun confirmationPolicy() {
        assertTrue(TemplateEngine.needsConfirmation("contohapp"))
        assertTrue(TemplateEngine.needsConfirmation("tel"))
        assertEquals(false, TemplateEngine.needsConfirmation("https"))
        assertEquals(false, TemplateEngine.needsConfirmation("http"))
    }

    @Test
    fun cleanLinksRemovesUrls() {
        assertEquals(
            "Sepatu Lari Rp199.000",
            TemplateEngine.cleanLinks(
                "Sepatu Lari Rp199.000 https://s.shopee.co.id/abc123"
            )
        )
        assertEquals(
            "Nama Produk",
            TemplateEngine.cleanLinks("https://tokopedia.com/x Nama   Produk")
        )
    }

    @Test
    fun extractFirstUrlFindsLink() {
        assertEquals(
            "https://www.facebook.com/share/p/abc/",
            TemplateEngine.extractFirstUrl(
                "Lihat ini https://www.facebook.com/share/p/abc/ bagus"
            )
        )
        assertEquals(
            "http://contoh.com/x",
            TemplateEngine.extractFirstUrl("http://contoh.com/x")
        )
        assertNull(TemplateEngine.extractFirstUrl("tidak ada link di sini"))
    }

    @Test
    fun homeUrlCutsToDomain() {
        assertEquals(
            "https://music.youtube.com/",
            TemplateEngine.homeUrl("https://music.youtube.com/search?q={encoded}")
        )
        assertEquals(
            "https://www.google.com/",
            TemplateEngine.homeUrl("https://www.google.com/search?q={encoded}")
        )
        assertEquals(
            "contohapp://",
            TemplateEngine.homeUrl("contohapp://search?q={encoded}")
        )
        assertEquals(null, TemplateEngine.homeUrl("tel:{query}"))
        assertEquals(null, TemplateEngine.homeUrl("mailto:{query}"))
    }

    @Test
    fun shareInitialTextByContent() {
        assertEquals("", TemplateEngine.shareInitialText("https://shopee.co.id/produk/123"))
        assertEquals("Hello world", TemplateEngine.shareInitialText("Hello world"))
        assertEquals(
            "Sepatu Lari",
            TemplateEngine.shareInitialText("Sepatu Lari https://shopee.co.id/produk/123")
        )
    }
}
