package com.tomdebres.hither.data

import android.content.Context
import android.content.Intent
import androidx.core.content.edit

/**
 * Where the search of the home network looks (DECISIONS 417, 418), in a **debug** build: null, the TV's own subnet, unless a test
 * or a scripted run named the places, by `adb shell am start -n com.tomdebres.hither/.MainActivity --es
 * com.tomdebres.hither.SEARCH 10.0.2.2:5056,10.0.2.2:5057` ("none" for nowhere at all; an empty value goes back to the subnet).
 * Kept, as [PlexAddress]'s switch is. The release build's own `SearchPlaces` has no such switch.
 */
object SearchPlaces {
    const val EXTRA = "com.tomdebres.hither.SEARCH"
    private const val PREFS = "hither-debug-switches"
    private const val KEY = "search_places"

    fun named(context: Context): List<String>? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)?.takeIf { it.isNotBlank() }
            ?.let { places -> if (places == "none") emptyList() else places.split(',').map { it.trim() } }

    /** A launch's extra, kept for later launches. */
    fun take(context: Context, intent: Intent?) {
        val named = intent?.getStringExtra(EXTRA) ?: return
        set(context, named)
    }

    /** For device tests: the places, "none", or empty for the subnet again. */
    fun set(context: Context, places: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit(commit = true) { putString(KEY, places) }
    }
}
