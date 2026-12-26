package com.tomdebres.hither.ui.components

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

/** Seerr's download sync runs once a minute: a page reads the server no oftener while something on it downloads. */
private const val RE_READ_MS = 60_000L

/**
 * Asks [read] once a minute while [downloading] and Hither is on screen. Behind the TV's Home or a player it asks nothing (before,
 * it went on for as long as Android kept Hither), and coming back a minute or more after the last read asks at once (DECISIONS 442).
 */
@Composable
fun WhileDownloading(downloading: Boolean, clock: () -> Long = SystemClock::elapsedRealtime, read: () -> Unit) {
    val owner = LocalLifecycleOwner.current
    val latest by rememberUpdatedState(read)
    LaunchedEffect(downloading, owner) {
        if (!downloading) return@LaunchedEffect
        var last = clock()
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(last + RE_READ_MS - clock())
                last = clock()
                latest()
            }
        }
    }
}
