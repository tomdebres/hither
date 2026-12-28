package com.tomdebres.hither.ui

import android.content.Intent
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tomdebres.hither.ui.media.installedTrailerApps
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Watch Trailer's own question to the device (DECISIONS 453), past the manifest's `<queries>`: an app that opens any web
 * page is seen and never chosen. `tv31` has one with no browser installed, Android TV's own stand-in.
 */
@RunWith(AndroidJUnit4::class)
class TrailerAppsTest {
    @Test
    fun anAppThatOpensAnyWebPageIsSeenAndNeverChosen() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        // not YouTube's: only what opens every page opens this one
        val page = "https://example.org/watch?v=abcdefghijk"
        val seen = context.packageManager.queryIntentActivities(Intent(Intent.ACTION_VIEW, Uri.parse(page)), 0)
        assertNotEquals("the app sees one that opens it", 0, seen.size)
        assertNull(installedTrailerApps(context).packageFor(page))
    }
}
