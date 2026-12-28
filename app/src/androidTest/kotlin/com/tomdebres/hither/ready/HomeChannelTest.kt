package com.tomdebres.hither.ready

import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.tvprovider.media.tv.PreviewChannel
import androidx.tvprovider.media.tv.PreviewChannelHelper
import androidx.tvprovider.media.tv.PreviewProgram
import androidx.tvprovider.media.tv.TvContractCompat
import androidx.tvprovider.media.tv.WatchNextProgram
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.tomdebres.hither.HitherApplication
import com.tomdebres.hither.MainActivity
import com.tomdebres.hither.core.model.MediaType
import com.tomdebres.hither.core.rules.TitleArt
import com.tomdebres.hither.core.rules.TitleLink
import com.tomdebres.hither.core.rules.parseTitleLink
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

/**
 * Hither's cards in the device's own TV provider, as a launcher reads them (DECISIONS 76): the
 * "Ready to Watch" channel, and nothing in Watch Next (454). Runs on `tv31`; touches only Hither's own rows,
 * and what Hither keeps about the last look.
 */
@RunWith(AndroidJUnit4::class)
class HomeChannelTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val app = context.applicationContext as HitherApplication
    private val publisher = TvHomePublisher(context)
    private val helper = PreviewChannelHelper(context)
    private val base = "http://10.0.2.2:5056/imageproxy/tmdb/t/p"

    private fun item(id: Int, type: MediaType = MediaType.MOVIE, readyAt: Long? = 1_800_000_000_000L + id) = HomeItem(
        key = "${type.api}:$id",
        type = type,
        tmdbId = id,
        art = TitleArt("Title $id", "2020", "$base/w300_and_h450_face/p$id.jpg", "$base/w780/b$id.jpg"),
        readyAt = readyAt,
    )

    /** When each card's title became ready, as a launcher reads it: every column asked for, as Shield Launcher does. */
    private fun readyTimes(): Map<String, Long?> {
        val channel = channels().single()
        return context.contentResolver.query(TvContractCompat.buildPreviewProgramsUriForChannel(channel.id), null, null, null, null)!!.use { c ->
            val time = c.getColumnIndexOrThrow("internal_provider_flag1")
            val key = c.getColumnIndexOrThrow("internal_provider_id")
            buildMap { while (c.moveToNext()) put(c.getString(key), if (c.isNull(time)) null else c.getLong(time)) }
        }
    }

    /** The app's own start empties Watch Next too: it has finished before a test plants anything. */
    @Before
    @After
    fun clean() = runBlocking {
        app.emptyingWatchNext.join()
        publisher.clear()
        ReadyStore(context).clear()
    }

    /** Titles in Watch Next as 0.8.2 wrote them. */
    @SuppressLint("RestrictedApi")
    private fun plantWatchNext(vararg ids: Int) {
        for (id in ids) {
            val builder = WatchNextProgram.Builder()
                .setWatchNextType(TvContractCompat.WatchNextPrograms.WATCH_NEXT_TYPE_NEW)
                .setLastEngagementTimeUtcMillis(1_800_000_000_000L + id)
            builder.setType(TvContractCompat.PreviewPrograms.TYPE_MOVIE)
            builder.setTitle("Title $id")
            builder.setDescription("Ready to Watch")
            builder.setIntentUri(publisher.intentFor(TitleLink(MediaType.MOVIE, id)).toUri(Intent.URI_INTENT_SCHEME).toUri())
            builder.setInternalProviderId("movie:$id")
            helper.publishWatchNextProgram(builder.build())
        }
        assertEquals("planted in Watch Next", ids.map { "movie:$it" }.toSet(), watchNext().map { it.internalProviderId }.toSet())
    }

    private fun channels(): List<PreviewChannel> = helper.allChannels

    private fun programs(): List<PreviewProgram> {
        val channel = channels().single { it.internalProviderId == TvHomePublisher.CHANNEL_ID }
        return query(TvContractCompat.buildPreviewProgramsUriForChannel(channel.id), PreviewProgram.PROJECTION, PreviewProgram::fromCursor)
            .sortedByDescending { it.weight }
    }

    private fun watchNext(): List<WatchNextProgram> =
        query(TvContractCompat.WatchNextPrograms.CONTENT_URI, WatchNextProgram.PROJECTION, WatchNextProgram::fromCursor)

    private fun <T> query(uri: Uri, projection: Array<String>, read: (android.database.Cursor) -> T): List<T> =
        context.contentResolver.query(uri, projection, null, null, null)!!.use { c -> buildList { while (c.moveToNext()) add(read(c)) } }

    @Test
    fun publishesTheChannelInOrderWithArtAndALinkIntoHither() = runBlocking {
        publisher.publish(listOf(item(3), item(1421, MediaType.TV), item(1)))
        val channel = channels().single()
        assertEquals("Ready to Watch", channel.displayName)
        assertEquals(TvHomePublisher.CHANNEL_ID, channel.internalProviderId)
        assertEquals(TvContractCompat.Channels.TYPE_PREVIEW, channel.type)

        val shown = programs()
        assertEquals(listOf("movie:3", "tv:1421", "movie:1"), shown.map { it.internalProviderId })
        val series = shown[1]
        assertEquals("Title 1421", series.title)
        // Why it is there (Tom, 2026-11-11).
        assertEquals("Ready to Watch", series.description)
        assertEquals(TvContractCompat.PreviewPrograms.TYPE_TV_SERIES, series.type)
        assertEquals(TvContractCompat.PreviewPrograms.TYPE_MOVIE, shown[0].type)
        assertEquals("$base/w300_and_h450_face/p1421.jpg", series.posterArtUri.toString())
        assertEquals(TvContractCompat.PreviewPrograms.ASPECT_RATIO_2_3, series.posterArtAspectRatio)
        assertEquals("$base/w780/b1421.jpg", series.thumbnailUri.toString())
        assertEquals(TvContractCompat.PreviewPrograms.ASPECT_RATIO_16_9, series.thumbnailAspectRatio)
        assertTrue(series.isBrowsable)

        // As a launcher starts it: Hither's activity, with the title's link.
        val intent = Intent.parseUri(series.intentUri.toString(), Intent.URI_INTENT_SCHEME)
        val target = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        assertEquals(MainActivity::class.java.name, target?.activityInfo?.name)
        assertEquals(context.packageName, intent.component?.packageName)
        assertEquals("tv:1421", parseTitleLink(intent.dataString)?.key)
        // The channel's own link opens Hither.
        val app = Intent.parseUri(channel.appLinkIntentUri.toString(), Intent.URI_INTENT_SCHEME)
        assertEquals(MainActivity::class.java.name, context.packageManager.resolveActivity(app, 0)?.activityInfo?.name)
    }

    @Test
    fun republishingChangesRowsInPlaceAndWritesNothingUnchanged() = runBlocking {
        publisher.publish(listOf(item(1), item(2), item(3)))
        val ids = programs().associate { it.internalProviderId to it.id }

        // The same again: nothing to write. (A ContentObserver on the provider sees none of its
        // writes on tv31, update or not, so the publisher counts its own.)
        val before = publisher.writes
        publisher.publish(listOf(item(1), item(2), item(3)))
        assertEquals("an unchanged publish wrote to the provider", before, publisher.writes)

        // 4 is new and first, 2 has gone, 1 and 3 keep their rows.
        publisher.publish(listOf(item(4), item(1), item(3)))
        val after = programs()
        assertEquals(listOf("movie:4", "movie:1", "movie:3"), after.map { it.internalProviderId })
        assertEquals(ids["movie:1"], after[1].id)
        assertEquals(ids["movie:3"], after[2].id)
        assertEquals(1, channels().size)
    }

    @Test
    fun aReadyTitleGoesInTheChannelAndNeverInWatchNext() = runBlocking {
        publisher.publish(listOf(item(1), item(1421, MediaType.TV)))
        assertEquals(listOf("movie:1", "tv:1421"), programs().map { it.internalProviderId })
        assertEquals(emptyList<String>(), watchNext().map { it.title })
    }

    /**
     * What 0.8.2 left in Watch Next goes as the app's process starts, here with no account and nothing ready; the
     * channel's own cards keep their rows. Once: a later start leaves Watch Next alone.
     */
    @Test
    fun theFirstStartAfterAnUpdateEmptiesWatchNextAndOnlyThat() = runBlocking {
        publisher.publish(listOf(item(1), item(2)))
        val channel = programs().map { it.id to it.internalProviderId }
        plantWatchNext(1, 2, 3)

        start()
        assertEquals(emptyList<String>(), watchNext().map { it.title })
        assertEquals(channel, programs().map { it.id to it.internalProviderId })

        plantWatchNext(4)
        start()
        assertEquals("asked of the provider once", listOf("movie:4"), watchNext().map { it.internalProviderId })
    }

    @Test
    fun emptyingWatchNextMakesNoChannel() = runBlocking {
        plantWatchNext(1)
        start()
        assertEquals(emptyList<String>(), watchNext().map { it.title })
        assertEquals(emptyList<PreviewChannel>(), channels())
    }

    /** Android's provider keeps the whole time and gives it back, and a changed or withdrawn one is written on its own. */
    @Test
    fun eachCardCarriesWhenItsTitleBecameReady() = runBlocking {
        publisher.publish(listOf(item(1), item(2), item(3, readyAt = null)))
        assertEquals(mapOf("movie:1" to 1_800_000_000_001L, "movie:2" to 1_800_000_000_002L, "movie:3" to null), readyTimes())
        val ids = programs().map { it.id }

        publisher.publish(listOf(item(1, readyAt = 1_900_000_000_000L), item(2, readyAt = null), item(3, readyAt = null)))
        assertEquals(mapOf("movie:1" to 1_900_000_000_000L, "movie:2" to null, "movie:3" to null), readyTimes())
        assertEquals("the same rows", ids, programs().map { it.id })
    }

    /**
     * The channel as 0.8.2 left it, with no times, and its Watch Next, which 2 had left when it was opened: as the update
     * starts the app the times go over, with nothing asked of a server, and 2 gets none.
     */
    @Test
    fun theUpdateGivesOldCardsTheirTimesFromWatchNext() = runBlocking {
        publisher.publish(listOf(item(3, readyAt = null), item(2, readyAt = null), item(1, readyAt = null)))
        val cards = programs().map { it.id to it.title }
        plantWatchNext(1, 3)

        start()
        assertEquals(mapOf("movie:1" to 1_800_000_000_001L, "movie:2" to null, "movie:3" to 1_800_000_000_003L), readyTimes())
        assertEquals("the cards are as they were", cards, programs().map { it.id to it.title })
        assertEquals(emptyList<String>(), watchNext().map { it.title })
    }

    /** The app's start, as Android makes it: the test's process has already had its own. */
    private suspend fun start() {
        InstrumentationRegistry.getInstrumentation().run { runOnMainSync { callApplicationOnCreate(app) } }
        app.emptyingWatchNext.join()
    }

    /** An update must not wait for somebody to open Hither: Android tells this receiver at once, and starts the process to. */
    @Test
    fun androidTellsHitherItWasUpdated() {
        val told = context.packageManager.queryBroadcastReceivers(Intent(Intent.ACTION_MY_PACKAGE_REPLACED).setPackage(context.packageName), 0)
        assertTrue("${told.map { it.activityInfo.name }}", UpdateReceiver::class.java.name in told.map { it.activityInfo.name })
    }

    @Test
    fun signingOutTakesTheChannelAndAnOldWatchNextEntryAway() = runBlocking {
        publisher.publish(listOf(item(1)))
        plantWatchNext(1)
        app.ready.forget()
        assertEquals(emptyList<PreviewChannel>(), channels())
        assertEquals(emptyList<String>(), watchNext().map { it.title })
    }

    @Test
    fun nothingReadyMakesNoChannel() = runBlocking {
        publisher.publish(emptyList())
        assertEquals(emptyList<PreviewChannel>(), channels())
        // A channel made earlier is emptied, not removed, when nothing is ready any more.
        publisher.publish(listOf(item(1)))
        publisher.publish(emptyList())
        assertEquals(1, channels().size)
        assertEquals(emptyList<PreviewProgram>(), programs())
    }

    @Test
    fun theBackgroundRefreshIsScheduledEveryThirtyMinutesOnANetwork() {
        ReadyWorker.schedule(context)
        val work = WorkManager.getInstance(context).getWorkInfosForUniqueWork(ReadyWorker.NAME).get(10, TimeUnit.SECONDS)
        val info = work.single()
        assertTrue(info.state == WorkInfo.State.ENQUEUED || info.state == WorkInfo.State.RUNNING)
        assertNotNull(info.periodicityInfo)
        assertEquals(TimeUnit.MINUTES.toMillis(30), info.periodicityInfo!!.repeatIntervalMillis)
        assertEquals(androidx.work.NetworkType.CONNECTED, info.constraints.requiredNetworkType)
    }
}
