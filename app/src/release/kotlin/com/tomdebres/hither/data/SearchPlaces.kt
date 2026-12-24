package com.tomdebres.hither.data

import android.content.Context
import android.content.Intent

/**
 * Where the search of the home network looks (DECISIONS 417, 418), in a **release** build: the TV's own subnet, always. The
 * debug build's `SearchPlaces` may be given places for tests; this one takes none from anywhere.
 */
object SearchPlaces {
    @Suppress("UNUSED_PARAMETER")
    fun named(context: Context): List<String>? = null

    @Suppress("UNUSED_PARAMETER")
    fun take(context: Context, intent: Intent?) = Unit
}
