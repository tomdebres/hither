package com.tomdebres.hither.ui.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.transformations
import coil3.transform.Transformation
import com.tomdebres.hither.ui.theme.Fade
import com.tomdebres.hither.ui.theme.Metrics
import com.tomdebres.hither.ui.theme.Tokens
import com.tomdebres.hither.ui.theme.easedAcross
import com.tomdebres.hither.ui.theme.easedDown
import kotlin.math.roundToInt

/** The backdrop is drawn at most 1920 px wide; it is decoded smaller (DECISIONS 62). */
private const val BACKDROP_WIDTH_PX = 1280
private const val BACKDROP_HEIGHT_PX = 533

/**
 * The backdrop across the top, full-bleed (tvOS's `TitleBackdrop`): core's 1920 x 800 picture drawn 960 x 400 dp, fading
 * into the slate at its foot and towards the left, where the words sit ([shade]). Nothing here moves when focus does. A
 * title's page and a person's.
 *
 * **The shades are painted into the picture once, as it loads** (450): over it they were two gradients across three quarters
 * of the screen, worked out again for every frame, and a Fire TV stick's GPU missed the frame. Until the picture comes, or
 * when it never does, they lie over the page's ground as they always did.
 */
@Composable
internal fun TitleBackdrop(url: String?, modifier: Modifier = Modifier, shade: BackdropShade = BackdropShade.PERSON) {
    val context = LocalContext.current
    val backdrop = remember(url, shade, context) {
        url?.let {
            ImageRequest.Builder(context).data(it).size(BACKDROP_WIDTH_PX, BACKDROP_HEIGHT_PX).transformations(PaintShade(shade)).build()
        }
    } ?: return
    val waiting = remember(shade) { ShadePainter(shade) }
    AsyncImage(
        model = backdrop,
        contentDescription = null,
        placeholder = waiting,
        error = waiting,
        // painted in the box's own shape
        contentScale = ContentScale.FillBounds,
        modifier = modifier.fillMaxWidth().height(Metrics.TitleBackdropHeight),
    )
}

/**
 * What lies over a backdrop: near solid at the left, under the poster and the words, clearing towards the top right; then
 * the foot, into the page. The words must read over a white picture ([at], `ThemeColoursTest`).
 */
internal enum class BackdropShade(val across: Fade, val foot: Fade) {
    PERSON(Fade(from = 0.92f, to = 0f, start = 0.5f, end = 1.15f), Fade(from = 0f, to = 1f, start = 0.1f, end = 0.85f)),

    /**
     * A title's own (424), lighter than a person's: as much of the picture as the words over it allow, which end at the
     * facts' box, with a shade of its own; and clear further down, as the next shelf stands higher.
     */
    TITLE(Fade(from = 0.86f, to = 0f, start = 0.56f, end = 1.15f), Fade(from = 0f, to = 1f, start = 0.4f, end = 0.96f)),
    ;

    /** How much of the slate lies over the backdrop at [x], [y], each a share of its width and height: both shades together. */
    fun at(x: Float, y: Float): Float = 1f - (1f - across.at(x)) * (1f - foot.at(y))
}

/** The shades alone, over whatever is behind. */
private class ShadePainter(shade: BackdropShade) : Painter() {
    private val across = easedAcross(Tokens.Background, shade.across)
    private val foot = easedDown(Tokens.Background, shade.foot)
    override val intrinsicSize: Size = Size.Unspecified

    override fun DrawScope.onDraw() {
        drawRect(across)
        drawRect(foot)
    }
}

/** Paints [shade] into a backdrop, off the main thread, and hands it over as the GPU's own bitmap: the frame that first draws it uploads nothing. */
private class PaintShade(private val shade: BackdropShade) : Transformation() {
    override val cacheKey = "backdrop shade ${shade.name}"

    override suspend fun transform(input: Bitmap, size: coil3.size.Size): Bitmap {
        val painted = paintShade(input, shade)
        return painted.copy(Bitmap.Config.HARDWARE, false) ?: painted
    }
}

/** [picture] filling the backdrop's shape from its top (what doesn't fit is cut), under [shade]. */
internal fun paintShade(picture: Bitmap, shade: BackdropShade): Bitmap {
    val painted = Bitmap.createBitmap(BACKDROP_WIDTH_PX, BACKDROP_HEIGHT_PX, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(painted)
    val width = painted.width.toFloat()
    val height = painted.height.toFloat()
    canvas.drawColor(Tokens.Background.toArgb())
    val scale = maxOf(width / picture.width, height / picture.height)
    val wide = (width / scale).roundToInt().coerceIn(1, picture.width)
    val high = (height / scale).roundToInt().coerceIn(1, picture.height)
    val left = (picture.width - wide) / 2
    val all = RectF(0f, 0f, width, height)
    canvas.drawBitmap(picture, Rect(left, 0, left + wide, high), all, Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG))
    fun over(fade: Fade, toX: Float, toY: Float) {
        val stops = fade.stops(Tokens.Background)
        val paint = Paint(Paint.DITHER_FLAG)
        paint.shader = LinearGradient(
            0f, 0f, toX, toY,
            IntArray(stops.size) { stops[it].second.toArgb() }, FloatArray(stops.size) { stops[it].first }, Shader.TileMode.CLAMP,
        )
        canvas.drawRect(all, paint)
    }
    over(shade.across, toX = width, toY = 0f)
    over(shade.foot, toX = 0f, toY = height)
    painted.setHasAlpha(false)
    return painted
}
