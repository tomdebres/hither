package com.tomdebres.hither.ui.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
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
    // dithered, so the slow fade has no steps
    val paint = Paint(Paint.DITHER_FLAG)
    fun light(colour: Color, strength: Float, x: Float, y: Float, reach: Float) {
        val stops = Fade(from = strength, to = 0f).stops(colour)
        paint.shader = RadialGradient(
            GLOW_WIDTH * x,
            GLOW_HEIGHT * y,
            GLOW_WIDTH * reach,
            IntArray(stops.size) { stops[it].second.toArgb() },
            FloatArray(stops.size) { stops[it].first },
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, GLOW_WIDTH.toFloat(), GLOW_HEIGHT.toFloat(), paint)
    }
    light(Tokens.GlowIndigo, strength = 0.42f, x = 0.28f, y = -0.15f, reach = 0.547f)
    light(Tokens.GlowPurple, strength = 0.30f, x = 0.80f, y = -0.20f, reach = 0.495f)
    bitmap.setHasAlpha(false)
    bitmap.asImageBitmap()
}

private const val GLOW_WIDTH = 960
private const val GLOW_HEIGHT = 540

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
