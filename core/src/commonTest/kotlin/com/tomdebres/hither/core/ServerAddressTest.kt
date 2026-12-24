package com.tomdebres.hither.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ServerAddressTest {
    private fun assertCandidates(typed: String, vararg expected: String) =
        assertEquals(expected.toList(), ServerAddress.candidates(typed), "for '$typed'")

    @Test
    fun aPublicNameMeansHttpsAndNothingElse() {
        assertCandidates("seerr.example.com", "https://seerr.example.com")
        assertCandidates("Seerr.Example.com:8443/", "https://seerr.example.com:8443")
    }

    @Test
    fun httpToAPublicNameOnlyWhenTyped() {
        assertCandidates("http://seerr.example.com", "https://seerr.example.com", "http://seerr.example.com")
        assertCandidates("http://seerr.example.com:5055", "http://seerr.example.com:5055")
        for (typed in listOf("seerr.example.com", "seerr.example.com:5055", "https://seerr.example.com", "https://192.0.2.10", "https://nas.local:5055")) {
            assertTrue(ServerAddress.candidates(typed).none { ServerAddress.isUnencrypted(it) }, "'$typed' asked without encryption")
        }
    }

    @Test
    fun anAddressInTheHomeTriesSeerrsPortAndBothSchemes() {
        for (host in listOf("192.0.2.10", "nas", "nas.local", "seerr.lan", "seerr.home.arpa")) {
            assertCandidates(host, "https://$host", "https://$host:5055", "http://$host", "http://$host:5055")
        }
        assertCandidates("192.0.2.10:5055", "https://192.0.2.10:5055", "http://192.0.2.10:5055")
        assertCandidates("http://192.0.2.10", "http://192.0.2.10", "http://192.0.2.10:5055")
        assertCandidates("http://192.0.2.10:5055", "http://192.0.2.10:5055")
    }

    @Test
    fun aBareIpv6AddressIsBracketed() {
        assertCandidates("http://[2001:db8::10]:5055", "http://[2001:db8::10]:5055")
        assertEquals("https://[2001:db8::10]", ServerAddress.normalise("2001:db8::10"))
        assertEquals("http://[2001:db8::10]:5055", ServerAddress.candidates("2001:db8::10").last())
    }

    @Test
    fun aPastedPageIsWalkedUpToWhereSeerrLives() {
        assertCandidates("https://seerr.example.com/login", "https://seerr.example.com")
        assertCandidates("https://seerr.example.com/discover/movies?genre=12#top", "https://seerr.example.com")
        assertCandidates("https://example.com/seerr/movie/603", "https://example.com/seerr", "https://example.com")
        assertCandidates("https://example.com/seerr/", "https://example.com/seerr", "https://example.com")
        assertCandidates("http://192.0.2.10:5055/api/v1/", "http://192.0.2.10:5055")
    }

    @Test
    fun surroundingSpaceIsDropped() = assertEquals("https://seerr.example.com", ServerAddress.normalise("  seerr.example.com  "))

    @Test
    fun nothingUsableIsNothing() {
        for (typed in listOf("", "   ", "http://", "https:///login", "ftp://seerr.example.com", "my server", "nas:99999", "nas:port", ":5055", "nas:5055]", "a:b]", "[nas", "nas]", "[]", "[::1]x")) {
            assertNull(ServerAddress.normalise(typed), "'$typed'")
        }
    }

    /** What the form compares as someone types: the same address however it is written, and another for another. */
    @Test
    fun theSameAddressReadsTheSame() {
        assertEquals(ServerAddress.normalise("seerr.example.com"), ServerAddress.normalise("https://seerr.example.com/login"))
        assertFalse(ServerAddress.normalise("192.0.2.1") == ServerAddress.normalise("192.0.2.10"))
    }

    @Test
    fun shownWithoutTheScheme() {
        assertEquals("192.0.2.10:5055", ServerAddress.shown("http://192.0.2.10:5055"))
        assertEquals("example.com/seerr", ServerAddress.shown("https://example.com/seerr/"))
    }

    @Test
    fun briefDropsSeerrsOwnPortAtHomeOnly() {
        assertEquals("192.0.2.10", ServerAddress.brief("http://192.0.2.10:5055"))
        assertEquals("nas.local", ServerAddress.brief("http://nas.local:5055"))
        assertEquals("192.0.2.10:8080", ServerAddress.brief("http://192.0.2.10:8080"))
        // Typed without its port, this one would not be found.
        assertEquals("seerr.example.com:5055", ServerAddress.brief("https://seerr.example.com:5055"))
        assertEquals("example.com/seerr", ServerAddress.brief("https://example.com/seerr/"))
    }
}
