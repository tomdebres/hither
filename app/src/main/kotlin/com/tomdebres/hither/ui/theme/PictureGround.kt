package com.tomdebres.hither.ui.theme

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.size.Scale
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** A picture painted into the ground ([paintPicture]), and the address it came from. */
internal class Painted(val url: String, val strip: ImageBitmap)

/**
 * The picture in a page's ground (DECISIONS 412): the one there, and the one coming in over it. What is asked for goes in
 * [next]; one fade runs at a time, to its end, so a picture asked for meanwhile waits its turn and nothing jumps.
 */
@Stable
internal class PictureGround(val look: PictureLook, private val fadeMs: Int) {
    var next: Painted? by mutableStateOf(null)
    var shown: Painted? by mutableStateOf(null)
        private set
    var coming: Painted? by mutableStateOf(null)
        private set

    /** How far [coming] has come in: read as it is drawn, never in composition. */
    val arrival = Animatable(0f)

    /** Fades each picture asked for in over the last. The system's "Remove animations" makes it a cut. */
    suspend fun run() {
        snapshotFlow { next }.filterNotNull().collect { picture ->
            if (picture === shown) return@collect
            try {
                arrival.snapTo(0f)
                coming = picture
                arrival.animateTo(1f, tween(fadeMs))
            } finally {
                shown = picture
                coming = null
            }
        }
    }
}

/** Draws [ground] over a page's own ([Page]'s `picture`), in a layer of its own: a fade redraws this and no row. */
@Composable
internal fun BoxScope.PictureStrip(ground: PictureGround) {
    LaunchedEffect(ground) { ground.run() }
    Box(
        Modifier
            .fillMaxWidth()
            .fillMaxHeight(ground.look.share)
            .graphicsLayer { }
            .drawBehind {
                val size = IntSize(size.width.roundToInt(), size.height.roundToInt())
                ground.shown?.let { drawImage(it.strip, dstSize = size, filterQuality = FilterQuality.Low) }
                ground.coming?.let { drawImage(it.strip, dstSize = size, alpha = ground.arrival.value, filterQuality = FilterQuality.Low) }
            }
            .testTag("ground picture"),
    )
}

/**
 * Discover's picture: the title with focus, once focus has rested on it for [REST_MS]. [rest] is told of focus by the
 * rows; nothing in them reads it back, so a move recomposes nothing more. A stop with no picture (See More, the bar, a
 * title without a backdrop) leaves the last one, so the page's top never blinks out on the way to the tabs.
 */
@Stable
internal class FocusedPicture {
    private var focused: (() -> String?)? by mutableStateOf(null)
    val ground = PictureGround(PictureLook.BAND, fadeMs = 400)

    /** Focus is on a title; [backdrop] reads its picture's address, which can come after focus does. */
    fun rest(backdrop: () -> String?) {
        focused = backdrop
    }

    suspend fun follow(context: Context, screen: IntSize) {
        snapshotFlow { focused?.invoke() to focused }.collectLatest { (url, _) ->
            if (url == null || url == (ground.next ?: ground.shown)?.url) return@collectLatest
            delay(REST_MS)
            paint(context, url, ground.look, screen)?.let { ground.next = it }
        }
    }
}

/** How long focus rests on a title before its picture comes (Tom's pick): a run along a row asks for none. */
private const val REST_MS = 500L

@Composable
internal fun BoxScope.FocusedPictureStrip(picture: FocusedPicture) {
    val context = LocalContext.current
    val screen = LocalWindowInfo.current.containerSize
    LaunchedEffect(picture, screen) { picture.follow(context, screen) }
    PictureStrip(picture.ground)
}

/**
 * [url]'s picture painted into the ground for a [screen] of this size, off the main thread and handed over as the GPU's own
 * bitmap, so the frame that first draws it uploads nothing. Null when it would not come. Kept on disk with every other
 * picture, but not in memory: what is kept there is the painted strip, and the posters need the room.
 */
private suspend fun paint(context: Context, url: String, look: PictureLook, screen: IntSize): Painted? = withContext(Dispatchers.Default) {
    if (screen.width <= 0 || screen.height <= 0) return@withContext null
    val width = minOf(screen.width, WIDEST)
    val height = (width.toFloat() * screen.height / screen.width).roundToInt()
    val request = ImageRequest.Builder(context)
        .data(url)
        .size(width, width * 800 / 1920)
        .scale(Scale.FILL)
        .allowHardware(false)
        .memoryCachePolicy(CachePolicy.DISABLED)
        .build()
    val picture = SingletonImageLoader.get(context).execute(request).image ?: return@withContext null
    val strip = paintPicture(picture.toBitmap(), look, width, height)
    Painted(url, (strip.copy(Bitmap.Config.HARDWARE, false) ?: strip).asImageBitmap())
}

/** A panel's own width at 1080p: a 4K one draws the strip at twice its size, as it does the glow. */
private const val WIDEST = 1920
