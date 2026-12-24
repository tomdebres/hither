package com.tomdebres.hither.core

/**
 * What the user types for the Seerr server, made into the base URLs it can mean. Seerr's API lives under `/api/v1`; the
 * user may type a bare name or an IP address, or paste any of Seerr's pages, and many know no ports (DECISIONS 400).
 * [ServerFinder] asks the candidates which is a Seerr.
 */
object ServerAddress {
    /**
     * The base URL what was [typed] most likely means, without a trailing slash, or null when nothing usable was typed. It
     * says which address the text is, so that a screen can tell whether it has changed; the one to call is [ServerFinder]'s.
     */
    fun normalise(typed: String): String? = candidates(typed).firstOrNull()

    /**
     * Every base URL [typed] can mean, the most preferred first; empty when nothing usable was typed.
     *
     * - The scheme typed is kept. Without one, a public name means https and nothing else: http sends the password in the
     *   clear across the internet, so only `http://` typed out asks for it (and https is tried before it).
     * - In the home (an IP address, a name of one word, `.local` and the like: [isLocal]) https comes first, then http, as
     *   a Seerr there rarely has a certificate.
     * - Without a port, the scheme's own, and in the home Seerr's 5055 after it.
     * - A page's path is walked up to where Seerr can live: `/seerr/discover/movies` is `/seerr`, then the root.
     */
    fun candidates(typed: String): List<String> {
        val parsed = parse(typed) ?: return emptyList()
        val local = isLocal(parsed.host)
        val schemes = when (parsed.scheme) {
            "https" -> listOf("https")
            // With a port typed the two schemes cannot both be there, and what was typed is what is meant.
            "http" -> if (local || parsed.port != null) listOf("http") else listOf("https", "http")
            else -> if (local) listOf("https", "http") else listOf("https")
        }
        val ports = when {
            parsed.port != null -> listOf(":${parsed.port}")
            local -> listOf("", ":$SEERR_PORT")
            else -> listOf("")
        }
        return schemes.flatMap { scheme ->
            ports.flatMap { port -> parsed.paths.map { path -> "$scheme://${parsed.host}$port$path" } }
        }
    }

    /** Whether [typed] names a scheme or a port itself: what is wrong with that very address is then worth saying. */
    internal fun isExact(typed: String): Boolean = parse(typed)?.let { it.scheme != null || it.port != null } ?: false

    /** Whether [typed] names a server in the home ([isLocal]). */
    fun isLocalName(typed: String): Boolean = parse(typed)?.let { isLocal(it.host) } ?: false

    /** [typed] over http where a public name was typed with no scheme, to tell a Seerr without https from no Seerr. */
    internal fun withoutEncryption(typed: String): String? =
        parse(typed)?.takeIf { it.scheme == null && !isLocal(it.host) }?.let { "http://${it.host}${it.port?.let { p -> ":$p" }.orEmpty()}${it.paths.first()}" }

    /** Whether [baseUrl] is reached without encryption: the form says so before a password is typed. */
    fun isUnencrypted(baseUrl: String): Boolean = baseUrl.startsWith("http://", ignoreCase = true)

    /** [baseUrl] as a person reads it: the host, its port and any path, without the scheme. */
    fun shown(baseUrl: String): String = baseUrl.substringAfter("://").trimEnd('/')

    /**
     * [baseUrl] in the few words a list or a heading has room for: [shown], without Seerr's own port in the home, where it goes
     * without saying (typed without it, the same server is found).
     */
    fun brief(baseUrl: String): String {
        val shown = shown(baseUrl)
        return if (isLocalName(baseUrl)) shown.removeSuffix(":$SEERR_PORT") else shown
    }

    /** The port Seerr listens on unless its owner chose another. */
    internal const val SEERR_PORT = 5055

    private class Parsed(val scheme: String?, val host: String, val port: Int?, val paths: List<String>)

    private fun parse(typed: String): Parsed? {
        var rest = typed.trim()
        val scheme = SCHEME.find(rest)?.groupValues?.get(1)?.lowercase()
        if (scheme != null) {
            if (scheme != "http" && scheme != "https") return null
            rest = rest.substringAfter("://")
        }
        rest = rest.substringBefore('?').substringBefore('#')
        val slash = rest.indexOf('/')
        val authority = (if (slash < 0) rest else rest.take(slash)).substringAfterLast('@').trim()
        val path = if (slash < 0) "" else rest.substring(slash)
        val (host, port) = hostAndPort(authority) ?: return null
        return Parsed(scheme, host, port, paths(path))
    }

    private fun hostAndPort(authority: String): Pair<String, Int?>? {
        if (authority.isEmpty() || authority.any { it.isWhitespace() }) return null
        // Brackets hold an IPv6 address and nothing else: a stray one is no address, and stopped the Apple TV app (438).
        if (authority.any { it == '[' || it == ']' } && !IPV6.matches(authority)) return null
        // An IPv6 address typed bare has no port to tell from its last group.
        if (!authority.startsWith("[") && authority.count { it == ':' } > 1) {
            return if (authority.all { it.isLetterOrDigit() || it in ":.%" }) "[$authority]" to null else null
        }
        val colon = authority.lastIndexOf(':').takeIf { it > authority.lastIndexOf(']') } ?: return authority.lowercase() to null
        val host = authority.take(colon).lowercase()
        if (host.isEmpty()) return null
        val digits = authority.substring(colon + 1)
        // "host:" is the host with its port not typed yet.
        if (digits.isEmpty()) return host to null
        val port = digits.toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
        return host to port
    }

    /** The base paths a page at [path] can be under, the longest first, the root last. */
    private fun paths(path: String): List<String> {
        val segments = path.split('/').filter { it.isNotBlank() }
        // Seerr's own pages and its API: what is before the first of them is where it lives.
        val page = segments.indexOfFirst { it.lowercase() in PAGES }
        val base = if (page >= 0) segments.take(page) else segments
        return (base.size downTo 0).map { n -> base.take(n).joinToString("") { "/$it" } }
    }

    /**
     * Whether [host] is in the home: an IP address, a name of one word, or under a suffix no public name has. tvOS opens
     * an address, a name of one word or `.local` over http and no other (DECISIONS 167); Android opens any.
     */
    internal fun isLocal(host: String): Boolean =
        host.startsWith("[") || IPV4.matches(host) || '.' !in host || LOCAL_SUFFIXES.any { host.endsWith(it) }

    private val SCHEME = Regex("^([A-Za-z][A-Za-z0-9+.-]*)://")
    private val IPV6 = Regex("""^\[[0-9A-Za-z:.%]+](:.*)?$""")
    private val IPV4 = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")
    private val LOCAL_SUFFIXES = listOf(".local", ".lan", ".home", ".internal", ".home.arpa", ".localdomain")

    /** The first part of every page in Seerr's web app (its `src/pages` at v3.5.2), and of its API. */
    private val PAGES = setOf(
        "api", "login", "setup", "discover", "movie", "tv", "person", "collection", "search", "requests", "issues", "blocklist",
        "blacklist", "users", "profile", "settings", "resetpassword",
    )
}
