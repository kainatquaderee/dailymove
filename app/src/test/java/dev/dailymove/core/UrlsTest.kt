package dev.dailymove.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlsTest {

    @Test
    fun hostIsReadBeforePathQueryPortAndFragment() {
        assertEquals("www.dailymotion.com", Urls.host("https://www.dailymotion.com/video/x123?playlist=x#t=1"))
        assertEquals("example.com", Urls.host("http://example.com:8080/x"))
        assertEquals("", Urls.host("not a url"))
    }

    @Test
    fun dailymotionAndCdnHostsAreInternal() {
        assertTrue(Urls.isInternal("https://www.dailymotion.com/"))
        assertTrue(Urls.isInternal("https://dailymotion.com/"))
        assertTrue(Urls.isInternal("https://m.dailymotion.com/video/x123"))
        assertTrue(Urls.isInternal("https://api.dailymotion.com/video/x123"))
        assertTrue(Urls.isInternal("https://graphql.api.dailymotion.com/"))
        assertTrue(Urls.isInternal("https://geo.dailymotion.com/player.js"))
        assertTrue(Urls.isInternal("https://static.neon-ssr.dailymotion.com/app.js"))
        assertTrue(Urls.isInternal("https://oauth2.dailymotion.com/authorize"))
        assertTrue(Urls.isInternal("https://s1.dmcdn.net/v/abc/thumb.jpg"))
        assertTrue(Urls.isInternal("https://www.dmcdn.net/v/abc/x.mp4"))
    }

    @Test
    fun unrelatedHostsAreExternal() {
        assertTrue(Urls.isExternal("https://example.com/"))
        assertTrue(Urls.isExternal("http://linktr.ee/someone"))
        assertTrue(Urls.isExternal("https://accounts.google.com/signin"))
        assertFalse(Urls.isExternal("https://www.dailymotion.com/video/x123"))
        assertFalse(Urls.isExternal("https://s1.dmcdn.net/v/abc/x.mp4"))
    }

    @Test
    fun lookalikeHostsAreNotInternal() {
        assertFalse(Urls.isInternal("https://evil-dailymotion.com/"))
        assertFalse(Urls.isInternal("https://dailymotion.com.evil.example/"))
        assertFalse(Urls.isInternal("https://notdmcdn.net/"))
    }

    @Test
    fun nonWebSchemesAreNotExternal() {
        assertFalse(Urls.isExternal("about:blank"))
        assertFalse(Urls.isExternal("javascript:void(0)"))
        assertFalse(Urls.isExternal("data:text/html,hello"))
        assertFalse(Urls.isExternal("blob:https://dailymotion.com/abc"))
        assertFalse(Urls.isExternal("mailto:someone@example.com"))
    }

    @Test
    fun firstLinkPullsUrlOutOfText() {
        assertEquals(
            "https://www.dailymotion.com/video/x123",
            Urls.firstLink("Watch this: https://www.dailymotion.com/video/x123."),
        )
        assertEquals(
            "https://example.com/a",
            Urls.firstLink("see (https://example.com/a)"),
        )
        assertEquals(null, Urls.firstLink("no links here"))
    }
}
