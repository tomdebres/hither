package com.tomdebres.hither.ui.discover

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.LazyListPrefetchStrategy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import com.tomdebres.hither.ui.theme.Metrics
import com.tomdebres.hither.ui.theme.PosterLockupHeight

// What Discover builds before it shows (451). Left to itself, a lazy list starts on the next row once the page is already
// moving, and then on two of its lockups: the rest were built in the frame that first showed them, 20 to 34 ms on a Fire TV
// stick, where a frame has 16.7. Built between frames, with the page at rest, a press only moves what is there.

/** A row of posters: its shelf's header, then the lockups, pictures and captions. */
internal val RowPitch = Metrics.ShelfHeader + PosterLockupHeight

/** The page's list: a row beyond the screen is built either way, so the one just left is there for the way back too. */
@OptIn(ExperimentalFoundationApi::class)
internal fun pageOfRows() = LazyListState(cacheWindow = LazyLayoutCacheWindow(ahead = RowPitch, behind = RowPitch))

/**
 * A row's list: built ahead with the page's row, its lockups are built one at a time. Left to itself it builds two so, and the
 * rest in one go as the row is measured.
 */
@OptIn(ExperimentalFoundationApi::class)
internal fun rowOfPosters() = LazyListState(prefetchStrategy = LazyListPrefetchStrategy(POSTERS_ACROSS))

/** The lockups that show in a row, the one cut at the screen's edge counted. */
private const val POSTERS_ACROSS = 7
