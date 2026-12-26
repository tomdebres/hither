package com.tomdebres.hither.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tomdebres.hither.ui.components.WhileDownloading
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A page with a download on it reads the server once a minute, on screen only (DECISIONS 442). */
@RunWith(AndroidJUnit4::class)
class WhileDownloadingTest {
    @get:Rule
    val rule = createComposeRule()

    private val owner = object : LifecycleOwner {
        val registry = LifecycleRegistry(this)
        override val lifecycle get() = registry
    }
    private var downloading by mutableStateOf(true)
    private var reads = 0

    /** Time spent away: the test's clock stands still for it, as nothing of Hither's runs. */
    private var away = 0L

    private fun show() {
        rule.mainClock.autoAdvance = false
        move(Lifecycle.State.RESUMED)
        rule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                WhileDownloading(downloading, clock = { rule.mainClock.currentTime + away }) { reads++ }
            }
        }
        pass(100)
    }

    private fun move(state: Lifecycle.State) = rule.runOnUiThread { owner.registry.currentState = state }

    private fun pass(ms: Long) {
        rule.mainClock.advanceTimeBy(ms)
        rule.waitForIdle()
    }

    @Test
    fun onceAMinuteWhileItDownloads() {
        show()
        pass(59_000)
        assertEquals(0, reads)
        pass(2_000)
        assertEquals(1, reads)
        pass(120_000)
        assertEquals(3, reads)
        rule.runOnUiThread { downloading = false }
        pass(300_000)
        assertEquals("the download has ended", 3, reads)
    }

    @Test
    fun nothingBehindHomeAndAtOnceOnComingBack() {
        show()
        pass(61_000)
        assertEquals(1, reads)
        move(Lifecycle.State.CREATED)
        pass(600_000)
        assertEquals("ten minutes behind the TV's Home", 1, reads)
        move(Lifecycle.State.RESUMED)
        pass(100)
        assertEquals("back, with what it shows ten minutes old", 2, reads)
        pass(59_000)
        assertEquals(2, reads)
        pass(2_000)
        assertEquals(3, reads)
    }

    @Test
    fun aShortTimeAwayKeepsTheMinute() {
        show()
        pass(30_000)
        move(Lifecycle.State.CREATED)
        away = 10_000
        move(Lifecycle.State.RESUMED)
        pass(100)
        assertEquals("forty seconds old", 0, reads)
        pass(21_000)
        assertEquals(1, reads)
    }
}
