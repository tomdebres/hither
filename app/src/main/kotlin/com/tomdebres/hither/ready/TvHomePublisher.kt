package com.tomdebres.hither.ready

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.media.tv.TvContract
import android.provider.BaseColumns
import androidx.annotation.VisibleForTesting
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.core.net.toUri
import androidx.tvprovider.media.tv.PreviewChannel
import androidx.tvprovider.media.tv.PreviewChannelHelper
import androidx.tvprovider.media.tv.PreviewProgram
import androidx.tvprovider.media.tv.TvContractCompat
import com.tomdebres.hither.MainActivity
import com.tomdebres.hither.R
import com.tomdebres.hither.core.model.MediaType
import com.tomdebres.hither.core.rules.TitleLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Hither's cards on the TV's home screen, in Android's TV provider (DECISIONS 76): one preview
 * channel, "Ready to Watch", which Google's launcher shows as a row and Shield Launcher under Hither's
 * tile. Nothing goes into Watch Next, which is for what somebody has started (DECISIONS 454); 0.8.2 and
 * earlier put ready titles there too, and [emptyWatchNext] takes those out.
 *
 * Each card is keyed by its title (`movie:550`, the programme's internal provider id), so a publish
 * changes rows in place: a title kept keeps its row, a new one is added, one gone is deleted, and a
 * row that has not changed is not written (a launcher redraws on every write). The provider gives an
 * app only its own rows; on a device without it (not a TV) every call does nothing.
 *
 * Art, as Shield Launcher's session asked (2026-11-11): the 2:3 poster in POSTER_ART_URI and the 16:9
 * backdrop in THUMBNAIL_URI, each with its aspect set, both from where the server's pictures come from (its image
 * proxy, or TMDB's image server, DECISIONS 382). A card
 * opens Hither's page for the title through an explicit intent ([intentFor]).
 *
 * When a title became ready is beside its card, in [READY_AT]: Shield Launcher puts the title in its Continue Watching
 * row by it, for 14 days (DECISIONS 456). Google's launcher doesn't read it.
 */
class TvHomePublisher(context: Context) : HomePublisher {
    private val context = context.applicationContext
    private val resolver get() = context.contentResolver
    private val helper by lazy { PreviewChannelHelper(this.context) }

    /** Rows written (inserted, updated or deleted) so far: a test's way to see that nothing unchanged is written. */
    @VisibleForTesting
    internal var writes = 0
        private set

    override suspend fun publish(items: List<HomeItem>) = withContext(Dispatchers.IO) {
        guarded { syncChannel(items) }
    }

    override suspend fun emptyWatchNext(): Boolean = withContext(Dispatchers.IO) {
        var emptied = false
        // First, so that a launcher finds each title in one place or both, never in neither.
        guarded { carryReadyTimes() }
        guarded { emptied = deleteWatchNextRows() }
        emptied
    }

    override suspend fun clear() = withContext(Dispatchers.IO) {
        guarded { helper.allChannels.forEach { helper.deletePreviewChannel(it.id) } }
        guarded { deleteWatchNextRows() }
    }

    /** The channel's programmes are [items], weighted so the first is shown first. Creates the channel the first time. */
    private fun syncChannel(items: List<HomeItem>) {
        val channelId = channelId(create = items.isNotEmpty()) ?: return
        val existing = rows(channelId)
        val wanted = items.mapIndexed { index, item ->
            // The library's builder has no setter for READY_AT, and its helper writes only what the library knows.
            item.key to previewProgram(channelId, item, weight = items.size - index).toContentValues().apply { put(READY_AT, item.readyAt) }
        }.toMap()
        for (row in existing) {
            val values = wanted[row.key]
            when {
                values == null -> wrote { helper.deletePreviewProgram(row.id) }
                changed(row.values, values) -> wrote { resolver.update(TvContractCompat.buildPreviewProgramUri(row.id), values, null, null) }
            }
        }
        val kept = existing.mapTo(HashSet()) { it.key }
        wanted.filterKeys { it !in kept }.values.forEach { wrote { resolver.insert(TvContractCompat.PreviewPrograms.CONTENT_URI, it) } }
    }

    /**
     * The channel's cards from 0.8.2 and earlier have no [READY_AT]. Its Watch Next entries say when each became ready
     * (their "last engagement"), and leave out the titles opened since, so the time goes over from there: at the update,
     * without waiting for the server.
     */
    private fun carryReadyTimes() {
        val channelId = channelId(create = false) ?: return
        val times = resolver.query(TvContractCompat.WatchNextPrograms.CONTENT_URI, WATCH_NEXT_TIMES, null, null, null)
            ?.use { c -> buildMap<String, Long> { while (c.moveToNext()) if (!c.isNull(0) && c.getLong(1) > 0) put(c.getString(0), c.getLong(1)) } }
            .orEmpty()
        for (row in rows(channelId)) {
            val readyAt = times[row.key]?.takeIf { row.values.getAsLong(READY_AT) == null } ?: continue
            wrote { resolver.update(TvContractCompat.buildPreviewProgramUri(row.id), ContentValues().apply { put(READY_AT, readyAt) }, null, null) }
        }
    }

    /**
     * Every Watch Next row the provider gives Hither (its own only) is deleted, one the person removed from the home
     * screen included: Android only hides those. False when the provider did not answer, so it can be tried again.
     */
    private fun deleteWatchNextRows(): Boolean {
        val ids = resolver.query(TvContractCompat.WatchNextPrograms.CONTENT_URI, arrayOf(BaseColumns._ID), null, null, null)
            ?.use { c -> buildList<Long> { while (c.moveToNext()) add(c.getLong(0)) } }
            ?: return false
        return ids.map { resolver.delete(TvContractCompat.buildWatchNextProgramUri(it), null, null) }.all { it >= 0 }
    }

    /** Hither's channel, made (and Android's launcher asked once to show it) when [create] and there is none. */
    private fun channelId(create: Boolean): Long? {
        val channels = helper.allChannels
        channels.firstOrNull { it.internalProviderId == CHANNEL_ID }?.let { return it.id }
        if (!create) return null
        val channel = PreviewChannel.Builder()
            .setDisplayName(context.getString(R.string.ready_channel))
            .setAppLinkIntentUri(appIntent().toUri(Intent.URI_INTENT_SCHEME).toUri())
            .setInternalProviderId(CHANNEL_ID)
            .setLogo(ContextCompat.getDrawable(context, R.mipmap.ic_launcher)!!.toBitmap(LOGO_PX, LOGO_PX))
            .build()
        val id = wrote { helper.publishChannel(channel) }
        // A preview channel shows on Google's launcher only once made browsable; a package's first
        // request is granted. Shield Launcher reads the channel either way.
        runCatching { TvContractCompat.requestChannelBrowsable(context, id) }
        return id
    }

    /**
     * A title's card. These are the setters Android's guide uses on `PreviewProgram.Builder`; lint calls
     * them restricted because the library declares them in a base class it marks as its own (it says so
     * on the concrete builder too), so the check is set aside here and nowhere else.
     */
    @SuppressLint("RestrictedApi")
    private fun previewProgram(channelId: Long, item: HomeItem, weight: Int): PreviewProgram {
        val builder = PreviewProgram.Builder()
        builder.setChannelId(channelId)
        builder.setWeight(weight)
        builder.setType(if (item.type == MediaType.TV) TvContractCompat.PreviewPrograms.TYPE_TV_SERIES else TvContractCompat.PreviewPrograms.TYPE_MOVIE)
        builder.setTitle(item.art.title)
        // Tom, 2026-11-11: the card says why it is there.
        builder.setDescription(context.getString(R.string.ready_to_watch))
        item.art.year?.let { builder.setReleaseDate(it) }
        item.art.poster?.let {
            builder.setPosterArtUri(it.toUri())
            builder.setPosterArtAspectRatio(TvContractCompat.PreviewPrograms.ASPECT_RATIO_2_3)
        }
        item.art.backdrop?.let {
            builder.setThumbnailUri(it.toUri())
            builder.setThumbnailAspectRatio(TvContractCompat.PreviewPrograms.ASPECT_RATIO_16_9)
        }
        // Shield Launcher tells titles apart by this intent URI (DECISIONS 143): tell its sessions before changing the
        // hither://title form.
        builder.setIntentUri(intentFor(TitleLink(item.type, item.tmdbId)).toUri(Intent.URI_INTENT_SCHEME).toUri())
        builder.setInternalProviderId(item.key)
        return builder.build()
    }

    private fun appIntent(): Intent =
        Intent(Intent.ACTION_MAIN).setComponent(ComponentName(context, MainActivity::class.java)).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)

    /** The explicit intent a card starts: Hither's activity, with the title's link. */
    fun intentFor(link: TitleLink): Intent =
        Intent(Intent.ACTION_VIEW, link.uri.toUri()).setComponent(ComponentName(context, MainActivity::class.java))

    private inline fun <T> wrote(write: () -> T): T = write().also { writes++ }

    /** A row's id and key read from the cursor itself (the library's getters for them are its own). */
    private fun row(c: Cursor): Row = Row(
        id = c.getLong(c.getColumnIndexOrThrow(BaseColumns._ID)),
        key = c.getColumnIndex(TvContractCompat.PreviewPrograms.COLUMN_INTERNAL_PROVIDER_ID).takeIf { it >= 0 && !c.isNull(it) }?.let(c::getString),
        values = PreviewProgram.fromCursor(c).toContentValues().apply {
            put(READY_AT, c.getColumnIndexOrThrow(READY_AT).let { if (c.isNull(it)) null else c.getLong(it) })
        },
    )

    /** The channel's programmes as the provider holds them. */
    private fun rows(channelId: Long): List<Row> =
        resolver.query(TvContractCompat.buildPreviewProgramsUriForChannel(channelId), PreviewProgram.PROJECTION + READY_AT, null, null, null)?.use { c ->
            buildList { while (c.moveToNext()) add(row(c)) }
        }.orEmpty()

    /** Whether a row differs from what it should hold, in what Hither writes. */
    private fun changed(row: ContentValues, wanted: ContentValues): Boolean =
        wanted.keySet().any { key -> key != "_id" && row.get(key)?.toString() != wanted.get(key)?.toString() }

    /** A provider that refuses (no TV provider on this device, or it is busy) leaves things as they are. */
    private inline fun guarded(block: () -> Unit) {
        try {
            block()
        } catch (_: SecurityException) {
        } catch (_: IllegalArgumentException) {
        } catch (_: IllegalStateException) {
        } catch (_: NullPointerException) {
            // PreviewChannelHelper's own way of saying the provider took nothing.
        } catch (_: java.io.IOException) {
        }
    }

    private class Row(val id: Long, val key: String?, val values: ContentValues)

    companion object {
        /** The channel's internal provider id: there is one. */
        const val CHANNEL_ID = "ready"

        /**
         * When the title became ready (ms since 1970, UTC); empty for one with no time, or opened before the update to
         * this. A number of the app's own, which Android keeps and gives to a launcher as it is (`HomeChannelTest`; its
         * start-time column exists in the contract, and the provider of Android 11 and 12 throws it away). Shield
         * Launcher reads it: tell its sessions before changing what is in it.
         */
        const val READY_AT = TvContract.PreviewPrograms.COLUMN_INTERNAL_PROVIDER_FLAG1
        private val WATCH_NEXT_TIMES = arrayOf(
            TvContractCompat.WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID,
            TvContractCompat.WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS,
        )
        private const val LOGO_PX = 160
    }
}
