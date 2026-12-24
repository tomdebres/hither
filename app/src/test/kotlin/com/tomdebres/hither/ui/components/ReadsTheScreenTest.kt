package com.tomdebres.hither.ui.components

import android.accessibilityservice.AccessibilityServiceInfo.CAPABILITY_CAN_REQUEST_FILTER_KEY_EVENTS
import android.accessibilityservice.AccessibilityServiceInfo.CAPABILITY_CAN_RETRIEVE_WINDOW_CONTENT
import android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_BRAILLE
import android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_GENERIC
import android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_SPOKEN
import android.view.accessibility.AccessibilityEvent.TYPES_ALL_MASK
import android.view.accessibility.AccessibilityEvent.TYPE_VIEW_FOCUSED
import android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which accessibility services Hither describes its screens for (DECISIONS 428): any that might read, and no others. */
class ReadsTheScreenTest {
    @Test
    fun aLaunchersHomeButtonDoesNotRead() {
        // Shield Launcher's two, as the Shield reports them.
        assertFalse(readsTheScreen(CAPABILITY_CAN_REQUEST_FILTER_KEY_EVENTS, FEEDBACK_GENERIC, 0))
        assertFalse(readsTheScreen(0, FEEDBACK_GENERIC, TYPE_WINDOW_STATE_CHANGED))
    }

    @Test
    fun aScreenReaderDoes() {
        assertTrue(readsTheScreen(CAPABILITY_CAN_RETRIEVE_WINDOW_CONTENT, FEEDBACK_SPOKEN, TYPES_ALL_MASK))
        // each of the three by itself: what it may ask for, how it answers, what it listens to
        assertTrue(readsTheScreen(CAPABILITY_CAN_RETRIEVE_WINDOW_CONTENT, FEEDBACK_GENERIC, 0))
        assertTrue(readsTheScreen(0, FEEDBACK_SPOKEN, 0))
        assertTrue(readsTheScreen(0, FEEDBACK_BRAILLE or FEEDBACK_GENERIC, 0))
        assertTrue(readsTheScreen(0, FEEDBACK_GENERIC, TYPE_WINDOW_STATE_CHANGED or TYPE_VIEW_FOCUSED))
    }
}
