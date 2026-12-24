package com.tomdebres.hither.ui

import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tomdebres.hither.ui.components.ComposeServices
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Compose still keeps its list of accessibility services where Hither empties it (DECISIONS 428). It is read by name, so a
 * new Compose can move it: Hither would carry on, slow again beside a launcher's Home button service, and only this says so.
 */
@RunWith(AndroidJUnit4::class)
class ScreenReadersTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun composesListIsWhereHitherLooks() {
        lateinit var view: View
        rule.setContent { view = LocalView.current }
        rule.runOnIdle {
            val services = ComposeServices.of(view)
            assertNotNull("Compose's list of services is not where Hither looks for it", services)
            services!!.none()
            assertEquals("emptied", emptyList<Any>(), services.kept)
            services.askAgain()
            assertNull("forgotten, so Compose asks again", services.kept)
        }
    }
}
