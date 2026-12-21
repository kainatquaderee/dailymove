package dev.dailymove.core

/**
 * URL predicates. Pure, so it is cheap to unit test and safe to call from
 * anywhere (page callbacks, intent handling, the client).
 */
object Urls {

    /** Where a cold start with no intent lands. */
    const val HOME = "https://www.dailymotion.com/"

    /**
     * Hosts the app keeps inside its own engine view. Dailymotion proper plus
     * the video CDN — those must NOT be treated as external, or tapping a
     * video would fling the user into a browser mid-playback.
     *
     * The webed.* telemetry hosts are deliberately NOT here; they are blocked
     * by the extension, never loaded.
     */
    val INTERNAL_HOSTS = listOf(
        "dailymotion.com",
        "dmcdn.net",
    )

    /** Host part of [url], or "" when it cannot be read. */
    fun host(url: String): String {
        val afterScheme = url.substringAfter("://", "")
        if (afterScheme.isEmpty()) return ""
        return afterScheme
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
            .substringBefore(':')
            .lowercase()
    }

    /** True when the app should handle [url] itself. */
    fun isInternal(url: String): Boolean {
        val h = host(url)
        if (h.isEmpty()) return false
        return INTERNAL_HOSTS.any { it == h || h.endsWith(".$it") }
    }

    /**
     * True when [url] should leave the app: an http(s) link that is not
     * Dailymotion infrastructure (login providers, ad landing pages, external
     * articles, …).
     */
    fun isExternal(url: String): Boolean {
        val scheme = url.substringBefore(':').lowercase()
        if (scheme != "http" && scheme != "https") return false
        return !isInternal(url)
    }

    /** First http(s) URL in arbitrary text (share sheets, plain links). */
    fun firstLink(text: String): String? =
        Regex("""https?://[^\s<>"'\\]+""").find(text)?.value?.let {
            it.trimEnd('.', ',', ';', ')', ']')
        }
}
