package com.tomdebres.hither.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import com.tomdebres.hither.ui.media.BackdropShade
import com.tomdebres.hither.ui.media.TitleBackdrop
import com.tomdebres.hither.ui.theme.Metrics
import com.tomdebres.hither.ui.theme.Tokens
import java.io.IOException
import kotlin.math.abs
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A title's backdrop by the screen's own pixels (450): the shades painted into the picture are the ones that lay over it
 * ([BackdropShade.at], which `ThemeColoursTest` reads the words on), once and not twice, and a picture that never comes
 * leaves them over the page. The picture goes through Coil's own engine, or nothing would paint it.
 */
@OptIn(DelicateCoilApi::class)
@RunWith(AndroidJUnit4::class)
class TitleBackdropTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var before: ImageLoader

    @Before
    fun standIn() {
        val context = rule.activity.applicationContext
        before = SingletonImageLoader.get(context)
        SingletonImageLoader.setUnsafe(
            ImageLoader.Builder(context).components {
                add(Interceptor { chain ->
                    val picture = when (chain.request.data) {
                        "white" -> Bitmap.createBitmap(1920, 800, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.White.toArgb()) }
                        // taller than the box: its top fills it, and the red below is cut
                        "tall" -> Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888).apply {
                            eraseColor(Color.Red.toArgb())
                            setPixels(IntArray(1920 * 804) { Color.White.toArgb() }, 0, 1920, 0, 0, 1920, 804)
                        }
                        else -> null
                    }
                    if (picture == null) {
                        ErrorResult(null, chain.request, IOException("no such picture"))
                    } else {
                        chain.withRequest(chain.request.newBuilder().data(picture).build()).proceed()
                    }
                })
            }.build(),
        )
    }

    @After
    fun putBack() = SingletonImageLoader.setUnsafe(before)

    private fun shown(url: String, shade: BackdropShade, ground: Color): PixelMap {
        rule.setContent {
            Box(Modifier.fillMaxWidth().height(Metrics.TitleBackdropHeight).background(ground).testTag("box")) { TitleBackdrop(url, shade = shade) }
        }
        return pixels()
    }

    private fun pixels() = rule.onNodeWithTag("box").captureToImage().toPixelMap()

    /** The most any channel is off [picture] under [shade], in 255ths, over a grid of the box. */
    private fun off(map: PixelMap, shade: BackdropShade, picture: Color): Int {
        var most = 0
        for (i in 0..24) for (j in 0..24) {
            val x = ((map.width - 1) * i / 24)
            val y = ((map.height - 1) * j / 24)
            val want = Tokens.Background.copy(alpha = shade.at((x + 0.5f) / map.width, (y + 0.5f) / map.height)).compositeOver(picture)
            val got = map[x, y]
            most = maxOf(most, channel(want.red, got.red), channel(want.green, got.green), channel(want.blue, got.blue))
        }
        return most
    }

    private fun channel(a: Float, b: Float) = abs(Math.round(a * 255) - Math.round(b * 255))

    /** On a black page, so a picture that isn't there cannot pass for a white one. */
    private fun painted(url: String, shade: BackdropShade) {
        shown(url, shade, Color.Black)
        rule.waitUntil(5_000) { pixels().let { it[it.width - 1, 0].red > 0.5f } }
        val most = off(pixels(), shade, Color.White)
        assertTrue("$shade's shades over a white picture are $most of 255 off", most <= LEAST_SEEN)
    }

    @Test
    fun aTitlesShadesAreInItsPicture() = painted("white", BackdropShade.TITLE)

    @Test
    fun aPersonsShadesAreInTheirPicture() = painted("white", BackdropShade.PERSON)

    @Test
    fun aTallerPictureFillsTheBoxFromItsTop() = painted("tall", BackdropShade.TITLE)

    @Test
    fun aPictureThatNeverComesLeavesTheShadesOverThePage() {
        val map = shown("none", BackdropShade.TITLE, Color.White)
        val most = off(map, BackdropShade.TITLE, Color.White)
        assertTrue("the shades over a white page are $most of 255 off", most <= LEAST_SEEN)
    }
}

/** A step nobody sees: the gradients run in 16 straight pieces along the curve, and dither. */
private const val LEAST_SEEN = 3
