package com.tomdebres.hither.core.rules

import com.tomdebres.hither.core.Permission
import com.tomdebres.hither.core.model.MediaType
import com.tomdebres.hither.core.model.User
import com.tomdebres.hither.core.model.MovieDetails
import com.tomdebres.hither.core.model.TvDetails
import kotlinx.serialization.Serializable

/*
 * The TV's home screen (M4, DECISIONS 76): Hither's own channel, "Ready to Watch". When the server is
 * asked again, what a card shows and the link it opens are decided here; the app writes the cards to
 * Android's TV provider.
 */

private const val MINUTE_MS = 60L * 1000

/** The background refresh's period (Tom, 2026-11-11: every 30 minutes, never more often). */
const val BACKGROUND_LOOK_MINUTES = 30L

/**
 * A background look is skipped when any look was made this recently: WorkManager runs the
 * periodic one anywhere in the last part of its period, so this leaves it room without letting
 * an arrival in the app and the background refresh both wake the server within minutes.
 */
const val BACKGROUND_GAP_MINUTES = 25L

/** Coming back to the app looks again at most once a minute, however often the remote toggles it. */
const val FOREGROUND_GAP_MS = MINUTE_MS

/**
 * Whether a look is due now, [lastLookMs] being the last one made (asked, whether it was answered
 * or not). In the background: not within [BACKGROUND_GAP_MINUTES] of the last. In the app (starting,
 * or coming back to the front): not within [FOREGROUND_GAP_MS]. A clock that went backwards counts
 * as due.
 */
fun lookDue(lastLookMs: Long?, nowMs: Long, background: Boolean): Boolean {
    val last = lastLookMs ?: return true
    val gap = if (background) BACKGROUND_GAP_MINUTES * MINUTE_MS else FOREGROUND_GAP_MS
    return nowMs < last || nowMs - last >= gap
}

/** What a home-screen card shows of a title, kept on the device so each title is asked for once. */
@Serializable
data class TitleArt(
    val title: String,
    val year: String? = null,
    /** 2:3 ([TmdbImage.POSTER]), from the server's image proxy or TMDB's ([imageUrl]). */
    val poster: String? = null,
    /** 16:9 ([TmdbImage.WIDE]), from the same place. */
    val backdrop: String? = null,
)

fun titleArt(details: MovieDetails, images: ImageSource): TitleArt = TitleArt(
    title = details.title,
    year = yearOf(details.releaseDate),
    poster = imageUrl(images, details.posterPath, TmdbImage.POSTER),
    backdrop = imageUrl(images, details.backdropPath, TmdbImage.WIDE),
)

fun titleArt(details: TvDetails, images: ImageSource): TitleArt = TitleArt(
    title = details.name,
    year = yearOf(details.firstAirDate),
    poster = imageUrl(images, details.posterPath, TmdbImage.POSTER),
    backdrop = imageUrl(images, details.backdropPath, TmdbImage.WIDE),
)

private fun yearOf(date: String?): String? = date?.take(4)?.takeIf { it.length == 4 && it.all(Char::isDigit) }

/** A title, as a home-screen card's link names it. */
data class TitleLink(val type: MediaType, val tmdbId: Int) {
    val key: String get() = "${type.api}:$tmdbId"

    /** `hither://title/movie/550`. */
    val uri: String get() = "$LINK_SCHEME://$LINK_HOST/${type.api}/$tmdbId"
}

const val LINK_SCHEME = "hither"
private const val LINK_HOST = "title"
private val LINK = Regex("^$LINK_SCHEME://$LINK_HOST/(movie|tv)/([1-9][0-9]{0,9})$")

/**
 * The title a link names, or null for anything that is not exactly `hither://title/<movie|tv>/<id>`:
 * another app may send Hither any link, and only this form opens a page.
 */
fun parseTitleLink(uri: String?): TitleLink? {
    val match = LINK.matchEntire(uri ?: return null) ?: return null
    val type = MediaType.fromApi(match.groupValues[1]) ?: return null
    val id = match.groupValues[2].toLongOrNull()?.takeIf { it <= Int.MAX_VALUE }?.toInt() ?: return null
    return TitleLink(type, id)
}

/**
 * Whether the account may see "N waiting for approval": it holds MANAGE_REQUESTS (or is an admin),
 * as `auth/me` says now (DECISIONS 14). Seerr's web shows its sidebar's pending count on that right.
 */
fun seesWaiting(user: User): Boolean = Permission.hasAny(user.permissions, Permission.MANAGE_REQUESTS)
