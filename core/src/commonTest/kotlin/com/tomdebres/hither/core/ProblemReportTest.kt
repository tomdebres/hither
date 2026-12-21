package com.tomdebres.hither.core

import io.ktor.http.Url
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ProblemReportTest {
    @Test
    fun theLinkOpensThePublicRepositorysForm() {
        val url = Url(ProblemReport("0.7.1 (17)", "Apple TV 4K (3rd generation)", "tvOS 26.5").link)
        assertEquals("https", url.protocol.name)
        assertEquals("github.com", url.host)
        assertEquals("/tomdebres/hither/issues/new", url.encodedPath)
        assertEquals("problem.yml", url.parameters["template"])
    }

    /**
     * GitHub's iPhone app opens an `issues/new` link as its own list of forms, with nothing filled in (Tom's phone,
     * 2026-12-21). The rules it gives iOS leave out an address with a `tab`, but for a profile's achievements.
     */
    @Test
    fun theLinkStaysOutOfGitHubsApp() {
        for (device in listOf("Apple TV HD", " ")) {
            val tab = Url(ProblemReport("0.7.1", device, "tvOS 26.5").link).parameters["tab"]
            assertTrue(!tab.isNullOrEmpty() && tab != "achievements", "tab is $tab")
        }
    }

    /** The screen's promise: what it shows is filled in, and nothing else about the TV is sent. */
    @Test
    fun theLinkCarriesWhatTheScreenShowsAndNothingElse() {
        val report = ProblemReport("0.7.1 (17)", "Apple TV 4K (3rd generation)", "tvOS 26.5")
        val sent = Url(report.link).parameters.entries().associate { (field, values) -> field to values.single() }
        val filled = mapOf("version" to report.version, "device" to report.device, "system" to report.system)
        assertEquals(filled + mapOf("template" to "problem.yml", "tab" to "1"), sent)
        assertEquals("0.7.1 (17)", report.version)
        assertEquals("Apple TV 4K (3rd generation)", report.device)
        assertEquals("tvOS 26.5", report.system)
    }

    /** A device's own name for itself cannot add a field, open another page or break the line. */
    @Test
    fun aDevicesWordsStayInTheirField() {
        val odd = "Box & Co=1#x?template=other.yml"
        val url = Url(ProblemReport("0.7.1", odd, "Android 11").link)
        assertEquals(setOf("template", "version", "device", "system", "tab"), url.parameters.names())
        assertEquals("problem.yml", url.parameters["template"])
        assertEquals(odd, url.parameters["device"])
        assertEquals("", url.fragment)
        assertEquals("Télé 4K", Url(ProblemReport("0.7.1", "Télé\n  4K ", "Android 11").link).parameters["device"])
    }

    /** Past 154 characters the code grows a size, past 192 another: a long name is cut, on the screen as in the link. */
    @Test
    fun aLongNameIsCutSoTheCodeStillReads() {
        val report = ProblemReport("0.7.1 (17)", "X".repeat(200), "Android 11")
        assertEquals(40, report.device.length)
        assertEquals(report.device, Url(report.link).parameters["device"])
        assertTrue(report.link.length <= 192, "${report.link.length} characters")
        assertTrue(ProblemReport("0.7.1 (17)", "NVIDIA SHIELD Android TV", "Android 11").link.length <= 154)
        assertTrue(ProblemReport("0.7.1 (17)", "Apple TV 4K (3rd generation)", "tvOS 26.5").link.length <= 154)
    }

    /** Codex's finding: a cut through the middle of an emoji sent a question mark in its place. */
    @Test
    fun aCutNeverSplitsACharacter() {
        val report = ProblemReport("0.7.1", "X".repeat(39) + "\uD83D\uDCFA", "Android 11")
        assertEquals("X".repeat(39), report.device)
        assertEquals(report.device, Url(report.link).parameters["device"])
    }

    @Test
    fun aFieldTheDeviceDoesNotSayIsLeftOut() {
        assertEquals(setOf("template", "version", "system", "tab"), Url(ProblemReport("0.7.1", " ", "Android 11").link).parameters.names())
    }
}
