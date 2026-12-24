package com.tomdebres.hither.ui.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

/**
 * The page's ground (DECISIONS 403): slate, with Hither's two brand colours as light behind its top, indigo from the left
 * and purple from the right, gone by half way down, as the Apple TV app's `PageGround`.
 *
 * Painted once, at half the panel's size (2 MB; a quarter shows its dither as hatching once stretched), and drawn as one
 * opaque picture in the place of the page's flat fill: a frame then costs the Shield one texture, where two see-through
 * gradients would be two more layers over every page. It never moves.
 */
private val Glow: ImageBitmap by lazy {
    val bitmap = Bitmap.createBitmap(GLOW_WIDTH, GLOW_HEIGHT, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(Tokens.Background.toArgb())
    canvas.drawLights(GLOW_WIDTH, GLOW_HEIGHT)
    bitmap.setHasAlpha(false)
    bitmap.asImageBitmap()
}

/** The two lights over whatever is on this canvas, placed for a screen [width] by [height]; a canvas may be its top part. */
private fun Canvas.drawLights(width: Int, height: Int) {
    // dithered, so the slow fade has no steps
    val paint = Paint(Paint.DITHER_FLAG)
    fun light(colour: Color, strength: Float, x: Float, y: Float, reach: Float) {
        val stops = Fade(from = strength, to = 0f).stops(colour)
        paint.shader = RadialGradient(
            width * x,
            height * y,
            width * reach,
            IntArray(stops.size) { stops[it].second.toArgb() },
            FloatArray(stops.size) { stops[it].first },
            Shader.TileMode.CLAMP,
        )
        drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    }
    light(Tokens.GlowIndigo, strength = 0.42f, x = 0.28f, y = -0.15f, reach = 0.547f)
    light(Tokens.GlowPurple, strength = 0.30f, x = 0.80f, y = -0.20f, reach = 0.495f)
}

private const val GLOW_WIDTH = 960
private const val GLOW_HEIGHT = 540

/**
 * A picture between the slate and the lights (DECISIONS 412), painted once into one opaque strip off the main thread:
 * [picture] across the screen's width, dimmed, under [look]'s slate, the lights over it as on [Glow]. Drawing it then costs
 * a frame one texture, and where the slate is solid the strip is the ground itself, so it has no edge. [width] by [height]
 * is the whole screen; the strip is its top [PictureLook.share].
 *
 * A picture brighter than its words can stand is dimmed until they read ([PictureLook.limit]), tried on a small copy.
 */
internal fun paintPicture(picture: Bitmap, look: PictureLook, width: Int, height: Int): Bitmap {
    var dim = 1f
    while (dim > DIMMEST) {
        val trial = paintStrip(picture, look, TRIAL_WIDTH, TRIAL_WIDTH * height / width, dim)
        val bright = brightness(trial, look, TRIAL_WIDTH * height / width)
        trial.recycle()
        if (bright <= look.limit) break
        dim *= 0.9f
    }
    return paintStrip(picture, look, width, height, dim)
}

private fun paintStrip(picture: Bitmap, look: PictureLook, width: Int, height: Int, dim: Float): Bitmap {
    val strip = Bitmap.createBitmap(width, (height * look.share).roundToInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(strip)
    canvas.drawColor(Tokens.Background.toArgb())
    val light = look.brightness * dim
    val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    paint.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setScale(light, light, light, 1f) })
    // the screen's width, from its top (a title page's 1920 x 800)
    canvas.drawBitmap(picture, null, RectF(0f, 0f, width.toFloat(), picture.height * width / picture.width.toFloat()), paint)
    val slate = look.slate
    val shade = Paint(Paint.DITHER_FLAG)
    shade.shader = LinearGradient(
        0f, 0f, 0f, strip.height.toFloat(),
        IntArray(slate.size) { Tokens.Background.copy(alpha = slate[it]).toArgb() }, null, Shader.TileMode.CLAMP,
    )
    canvas.drawRect(0f, 0f, width.toFloat(), strip.height.toFloat(), shade)
    canvas.drawLights(width, height)
    strip.setHasAlpha(false)
    return strip
}

/** The luminance 95 in 100 of the pixels behind [look]'s words stay under, on a [strip] of a screen [height] high. */
private fun brightness(strip: Bitmap, look: PictureLook, height: Int): Float {
    val from = (height * look.wordsFrom).toInt()
    val rows = ((height * look.wordsTo).toInt().coerceAtMost(strip.height) - from).coerceAtLeast(1)
    val pixels = IntArray(strip.width * rows)
    strip.getPixels(pixels, 0, strip.width, 0, from, strip.width, rows)
    return pixels.map { Color(it).luminance() }.sorted()[pixels.size * 95 / 100]
}

private const val TRIAL_WIDTH = 160
private const val DIMMEST = 0.2f

/** How a picture lies in the ground ([paintPicture]): what Tom picked on 21 December 2026 (DECISIONS 412). */
internal enum class PictureLook(
    /** How much of the screen's height the strip covers, from the top. */
    val share: Float,
    /** The picture's brightness before the slate and the lights. */
    val brightness: Float,
    /** How much slate lies over the picture, evenly spaced from the strip's top to its foot. */
    val slate: FloatArray,
    /** Where words stand on it, shares of the screen's height, and the most light behind them. */
    val wordsFrom: Float,
    val wordsTo: Float,
    val limit: Float,
) {
    /**
     * Discover's: the focused title's, across the top only, at 65% brightness and 90% strength, gone between 7% and half of
     * the screen's height, behind the first row's posters (423). The bar's grey words keep 3:1 on it and its white ones 5.8:1, as on the
     * picture Tom saw.
     */
    BAND(
        share = BAND_SHARE, brightness = 0.65f, wordsFrom = 0.05f, wordsTo = 0.17f, limit = 0.132f,
        slate = Fade(from = 0.1f, to = 1f, start = 0.07f / BAND_SHARE).let { fade -> FloatArray(33) { fade.at(it / 32f) } },
    ),

}

private const val BAND_SHARE = 0.5f

/** The ground with its light behind whatever this holds ([Page]). */
internal fun Modifier.glowingGround(): Modifier = drawBehind {
    drawImage(Glow, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.Low)
}

/**
 * A shade going [from] one strength [to] another along a smooth curve between [start] and [end], shares of the length it
 * crosses; past 1, it ends off the edge, part way. A straight fade stops dead, and the eye sees a line where it does
 * (tvOS's 398).
 */
internal class Fade(private val from: Float, private val to: Float, private val start: Float = 0f, private val end: Float = 1f) {
    /** Its strength at [share] of the length. */
    fun at(share: Float): Float {
        val t = ((share - start) / (end - start)).coerceIn(0f, 1f)
        return from + (to - from) * t * t * (3 - 2 * t)
    }

    /** [colour] at each of a gradient's stops. */
    fun stops(colour: Color): Array<Pair<Float, Color>> = Array(STEPS + 1) { step ->
        val share = step / STEPS.toFloat()
        share to colour.copy(alpha = at(share))
    }
}

private const val STEPS = 16

/** A [fade] across: a picture's shade under words, clearing towards its right. */
internal fun easedAcross(colour: Color, fade: Fade): Brush = Brush.horizontalGradient(*fade.stops(colour))

/** A [fade] downwards: a picture's foot into the page. */
internal fun easedDown(colour: Color, fade: Fade): Brush = Brush.verticalGradient(*fade.stops(colour))
