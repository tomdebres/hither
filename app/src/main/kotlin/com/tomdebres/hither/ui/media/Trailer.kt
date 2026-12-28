package com.tomdebres.hither.ui.media

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * The app on this TV that plays a trailer (DECISIONS 96, 98, 453): Hither hands it the YouTube watch link
 * and fetches nothing from YouTube itself, as Play on Plex hands its link to Plex (68). The manifest's
 * `<queries>` lets the app see them; nothing else about them is read or sent.
 */
fun interface TrailerApp {
    /** The package that opens [link]: YouTube's own TV app if it does, else another YouTube app; null for none, and never a web browser. */
    fun packageFor(link: String): String?
}

/** The YouTube app for Android TV (Google TV and Android TV alike). */
const val YOUTUBE_TV = "com.google.android.youtube.tv"

/** The YouTube app for Fire TV, the same app under Amazon's name. */
const val YOUTUBE_FIRE_TV = "com.amazon.firetv.youtube"

/** A page no YouTube app has a reason to open (a name kept for examples, RFC 2606). It is only asked about, never opened. */
private const val ANY_PAGE = "https://example.com/"

/**
 * The app to hand a trailer to: of the packages that open its link ([openTheLink]), YouTube's own TV apps first, then the
 * first that doesn't open any web page too ([openAnyPage]). An app that does is a web browser, which Google Play's TV rules
 * (TV-WB) don't let a TV app open; SmartTube and its like name YouTube's hosts alone, so they stay (453).
 */
fun trailerPackage(openTheLink: List<String>, openAnyPage: Set<String>): String? =
    listOf(YOUTUBE_TV, YOUTUBE_FIRE_TV).firstOrNull { it in openTheLink } ?: openTheLink.firstOrNull { it !in openAnyPage }

/**
 * The apps on this device that open a trailer's link, asked of the package manager for the very link, so an app the person
 * has set to open YouTube's links is the one it names. The second question is asked with `MATCH_ALL`: every browser, not only
 * the default one.
 */
fun installedTrailerApps(context: Context): TrailerApp = TrailerApp { link ->
    fun packagesFor(page: String, flags: Int) = context.packageManager
        .queryIntentActivities(Intent(Intent.ACTION_VIEW, Uri.parse(page)), flags)
        .map { it.activityInfo.packageName }
    trailerPackage(openTheLink = packagesFor(link, 0), openAnyPage = packagesFor(ANY_PAGE, PackageManager.MATCH_ALL).toSet())
}

/** How the media page finds a trailer's app: the device's own, unless a test provides one (`tv31` has no YouTube). */
val LocalTrailerApp = staticCompositionLocalOf<(Context) -> TrailerApp> { ::installedTrailerApps }

/** The intent that opens [link] in the app [packageName], and nothing else. */
fun trailerIntent(link: String, packageName: String): Intent =
    Intent(Intent.ACTION_VIEW, Uri.parse(link))
        .setPackage(packageName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
