package com.tomdebres.hither.ui.media

import org.junit.Assert.assertEquals
import org.junit.Test

/** The facts' lists of names (DECISIONS 425): three and a count, as Seerr's own page, so the box stays about as tall as the poster. */
class ShortNamesTest {
    @Test
    fun aLongListSaysThreeAndCountsTheRest() {
        assertEquals("One, Two, Three\u00A0+9", shortNames("One, Two, Three, Four, Five, Six, Seven, Eight, Nine, Ten, Eleven, Twelve"))
        assertEquals("One, Two, Three\u00A0+2", shortNames("One, Two, Three, Four, Five"))
    }

    @Test
    fun fourOrFewerAreAllSaid() {
        assertEquals("One, Two, Three, Four", shortNames("One, Two, Three, Four"))
        assertEquals("One", shortNames("One"))
    }

    @Test
    fun aCompanysOwnEndingIsNotAName() {
        assertEquals("One, Inc., Two, Ltd., Three, Four", shortNames("One, Inc., Two, Ltd., Three, Four"))
        assertEquals("One, Inc., Two, Three\u00A0+2", shortNames("One, Inc., Two, Three, Four, Cooper, LLC"))
    }
}
