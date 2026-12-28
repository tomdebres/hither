package com.tomdebres.hither.ui.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Which app a trailer's link goes to (DECISIONS 453): a YouTube app, never a web browser. The device's own answers are `TrailerAppsTest`'s. */
class TrailerPackageTest {
    private val browser = "com.example.browser"
    private val otherBrowser = "com.example.browser.two"
    private val smartTube = "com.example.smarttube"

    @Test
    fun aWebBrowserIsNeverChosen() {
        assertNull(trailerPackage(listOf(browser, otherBrowser), setOf(browser, otherBrowser)))
        assertNull(trailerPackage(emptyList(), setOf(browser)))
    }

    @Test
    fun anotherYouTubeAppIsChosenWhereverTheBrowserStands() {
        assertEquals(smartTube, trailerPackage(listOf(browser, smartTube), setOf(browser)))
        assertEquals(smartTube, trailerPackage(listOf(smartTube, browser), setOf(browser)))
    }

    @Test
    fun youTubesOwnTvAppComesFirst() {
        assertEquals(YOUTUBE_TV, trailerPackage(listOf(browser, smartTube, YOUTUBE_TV), setOf(browser)))
        assertEquals(YOUTUBE_FIRE_TV, trailerPackage(listOf(browser, smartTube, YOUTUBE_FIRE_TV), setOf(browser)))
    }

    @Test
    fun youTubesOwnAppIsNotChosenWhereItDoesNotOpenTheLink() {
        assertNull(trailerPackage(listOf(browser), setOf(browser, YOUTUBE_TV)))
    }
}
