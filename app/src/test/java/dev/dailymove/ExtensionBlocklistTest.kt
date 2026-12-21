package dev.dailymove

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the ad-block extension's configuration: the manifest must grant the
 * blocking APIs, and the host list must never swallow Dailymotion first-party
 * infrastructure (site, API, player, CDN, login).
 */
class ExtensionBlocklistTest {

    private val extDir: File = listOf(
        File("src/main/assets/dailymove_ext"),
        File("app/src/main/assets/dailymove_ext"),
    ).first { it.isDirectory }

    private val background: String by lazy {
        File(extDir, "background.js").readText()
    }

    private val blockedHosts: List<String> by lazy {
        val block = background.substringAfter("var BLOCKED_HOSTS = [", "")
            .substringBefore("];")
        Regex("\"([^\"]+)\"").findAll(block).map { it.groupValues[1].lowercase() }.toList()
    }

    /** Mirrors blockedHost() in background.js. */
    private fun wouldBlock(host: String): Boolean {
        val h = host.lowercase()
        if (h in blockedHosts) return true
        var rest = h
        while (true) {
            val dot = rest.indexOf('.')
            if (dot < 0) return false
            rest = rest.substring(dot + 1)
            if (rest in blockedHosts) return true
            if (!rest.contains('.')) return false
        }
    }

    @Test
    fun manifestDeclaresBlockingPermissions() {
        val manifest = File(extDir, "manifest.json").readText()
        assertTrue(manifest.contains("\"manifest_version\": 2"))
        for (perm in listOf("geckoViewAddons", "nativeMessaging", "webRequest", "webRequestBlocking")) {
            assertTrue("manifest missing permission: $perm", manifest.contains("\"$perm\""))
        }
        assertTrue(manifest.contains("\"id\": \"dailymove@local\""))
        assertTrue(manifest.contains("\"background.js\""))
    }

    @Test
    fun firstPartyDailymotionInfrastructureIsNeverBlocked() {
        val firstParty = listOf(
            "www.dailymotion.com",
            "dailymotion.com",
            "m.dailymotion.com",
            "api.dailymotion.com",
            "graphql.api.dailymotion.com",
            "search.api.dailymotion.com",
            "oauth2.dailymotion.com",
            "legal.dailymotion.com",
            "geo.dailymotion.com",
            "static.neon-ssr.dailymotion.com",
            "s1.dmcdn.net",
            "www.dmcdn.net",
            "dmcdn.net",
        )
        for (host in firstParty) {
            assertFalse("first-party host blocked: $host", wouldBlock(host))
        }
    }

    @Test
    fun adAndTrackerHostsAreBlocked() {
        assertTrue(blockedHosts.size >= 50)
        for (host in listOf(
            "imasdk.googleapis.com",
            "doubleclick.net",
            "googlesyndication.com",
            "pubmatic.com",
            "criteo.com",
            "taboola.com",
            "webed.dm-event.net",
            "webed.dailymotionbus.com",
            "report.dailymotion.com",
            "pbstck.com",
        )) {
            assertTrue("expected blocked host missing: $host", wouldBlock(host))
            assertTrue("subdomain should be blocked: $host", wouldBlock("sub.$host"))
        }
    }

    @Test
    fun backgroundUsesBlockingListenerAndNativePort() {
        assertTrue(background.contains("webRequest.onBeforeRequest.addListener"))
        assertTrue(background.contains("[\"blocking\"]"))
        assertTrue(background.contains("return { cancel: true }"))
        assertTrue(background.contains("connectNative(\"dailymove\")"))
        assertTrue(background.contains("cmd === \"blocking\""))
        assertTrue(background.contains("type: \"blocked\""))
    }
}
