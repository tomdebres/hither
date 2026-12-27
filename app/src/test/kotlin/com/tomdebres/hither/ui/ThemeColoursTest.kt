package com.tomdebres.hither.ui

import androidx.compose.ui.graphics.Color
import com.tomdebres.hither.core.model.MediaType
import com.tomdebres.hither.core.rules.BadgeKind
import com.tomdebres.hither.ui.media.FACTS_FILL
import com.tomdebres.hither.ui.media.BackdropShade
import com.tomdebres.hither.ui.theme.HitherColors
import com.tomdebres.hither.ui.theme.Metrics
import com.tomdebres.hither.ui.theme.REQUEST_SHADE
import com.tomdebres.hither.ui.theme.Tokens
import com.tomdebres.hither.ui.theme.colour
import com.tomdebres.hither.ui.theme.mark
import com.tomdebres.hither.ui.theme.pill
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The palette's rules that are numbers (A1, DECISIONS 292), computed from the colours themselves: what must read reads,
 * and nothing tv-material draws for selection is indigo.
 */
class ThemeColoursTest {
    /**
     * Every status glyph's mark reads on its disc, 3:1 at least (WCAG's for a graphic; tvOS's F27: a white bell on
     * Seerr's yellow is 1.9:1, a white tick on its green 2.3:1).
     */
    @Test
    fun glyphMarksReadOnTheirDiscs() {
        for (kind in BadgeKind.entries) {
            val ratio = contrast(kind.colour, kind.mark)
            assertTrue("$kind's mark on its disc: ${"%.1f".format(ratio)}:1", ratio >= 3.0)
        }
    }

    /** The words Hither draws read where they are drawn, 4.5:1 at least (WCAG's for text). */
    @Test
    fun wordsRead() {
        val pairs = listOf(
            Triple("white words on the prominent button's indigo", Color.White, Tokens.Accent),
            Triple("secondary words on a surface", Tokens.TextSecondary, Tokens.Surface),
            Triple("secondary words on the page", Tokens.TextSecondary, Tokens.Background),
            // the brightest the light behind a page's top gets: both colours at their full strength, one over the other
            Triple("secondary words on the page's light", Tokens.TextSecondary, Tokens.GlowPurple.copy(alpha = 0.30f).over(Tokens.GlowIndigo.copy(alpha = 0.42f).over(Tokens.Background))),
            Triple("a request card's words over a white picture", Tokens.Text, Tokens.Placeholder.copy(alpha = REQUEST_SHADE).over(Color.White)),
            Triple("an error's words on a surface", Tokens.ErrorText, Tokens.Surface),
            Triple("a destructive button's words at rest", Tokens.Destructive, Tokens.Surface),
            Triple("a destructive button's words with focus, on the focused white", Tokens.DestructiveFocused, HitherColors.onSurface),
            Triple("a field's placeholder at rest", Tokens.FieldPrompt, Tokens.Field),
            Triple("a focused field's placeholder", Tokens.FieldFocusedPrompt, Tokens.FieldFocused),
            Triple("a focused field's words", Tokens.FieldFocusedText, Tokens.FieldFocused),
            Triple("a focused button's words", HitherColors.inverseOnSurface, HitherColors.onSurface),
        )
        for ((what, words, ground) in pairs) {
            val ratio = contrast(words, ground)
            assertTrue("$what: ${"%.1f".format(ratio)}:1", ratio >= 4.5)
        }
    }

    /** A pill's words read on its fill, 4.5:1 at least (rule 4, 403): the statuses' and the two kinds of title. */
    @Test
    fun pillWordsReadOnTheirFills() {
        val pills = BadgeKind.entries.associate { "$it" to it.pill } + MediaType.entries.associate { "$it" to it.pill }
        for ((what, pill) in pills) {
            val ratio = contrast(pill.words, pill.fill)
            assertTrue("$what's words on its pill: ${"%.1f".format(ratio)}:1", ratio >= 4.5)
        }
    }

    /**
     * The words over a title's backdrop read when it is white behind them (403, 424): the grey ones (the metadata, the
     * crew's jobs) across all of [Metrics.HeroWords], 4.5:1, from the metadata's top down; the title's white ones 4.5:1 too,
     * from the pills down, as a long title gets smaller. And the grey ones in the facts' box, on its own shade.
     */
    @Test
    fun wordsOverAWhiteBackdropRead() {
        val left = (Metrics.SideMargin + Metrics.HeroPosterWidth + Metrics.HeroPosterGap).value
        fun worst(words: Color, wide: Float, from: Float): Double = (0..20).minOf { step ->
            val x = left + wide * step / 20
            (from.toInt()..Metrics.TitleBackdropHeight.value.toInt() step 4).minOf { y ->
                contrast(words, Tokens.Background.copy(alpha = BackdropShade.TITLE.at(x / 960f, y / Metrics.TitleBackdropHeight.value)).over(Color.White))
            }
        }
        val metadata = worst(Tokens.TextSecondary, Metrics.HeroWords.value, from = 90f)
        val title = worst(Tokens.Text, Metrics.HeroWords.value, from = Metrics.HeroTop.value)
        val box = Tokens.Background.copy(alpha = FACTS_FILL)
        val facts = (0..20).minOf { step ->
            val x = 960f - Metrics.SideMargin.value - Metrics.FactsWidth.value * step / 20
            contrast(Tokens.TextSecondary, box.over(Tokens.Background.copy(alpha = BackdropShade.TITLE.at(x / 960f, Metrics.HeroTop.value / Metrics.TitleBackdropHeight.value)).over(Color.White)))
        }
        assertTrue("the metadata line over a white backdrop: ${"%.1f".format(metadata)}:1", metadata >= 4.5)
        assertTrue("the title over a white backdrop: ${"%.1f".format(title)}:1", title >= 4.5)
        assertTrue("the facts over a white backdrop: ${"%.1f".format(facts)}:1", facts >= 4.5)
    }

    /**
     * Rule 1 and 3 through tv-material: its tabs, tab indicator, switches, checkboxes and chips read `primary`,
     * `secondary` and their containers, so those are slate's greys at most (403: a faint blue, where indigo's channels are
     * 0.6 apart), and a focused card's edge (`border`) is white.
     */
    @Test
    fun theSchemeIsNeutralWhereTvMaterialReadsSelection() {
        val roles = mapOf(
            "primary" to HitherColors.primary,
            "onPrimary" to HitherColors.onPrimary,
            "primaryContainer" to HitherColors.primaryContainer,
            "onPrimaryContainer" to HitherColors.onPrimaryContainer,
            "secondary" to HitherColors.secondary,
            "secondaryContainer" to HitherColors.secondaryContainer,
            "onSecondaryContainer" to HitherColors.onSecondaryContainer,
            "tertiary" to HitherColors.tertiary,
            "surfaceTint" to HitherColors.surfaceTint,
            "inverseSurface" to HitherColors.inverseSurface,
            "border" to HitherColors.border,
        )
        val hued = roles.filterValues { maxOf(it.red, it.green, it.blue) - minOf(it.red, it.green, it.blue) > 0.12f }.keys
        assertEquals("roles with more of a hue than slate", emptySet<String>(), hued)
        assertEquals("a focused card's edge", Color.White, HitherColors.border)
        assertEquals("the page", Color(0xFF111827), HitherColors.background)
    }

    /** This see-through colour over an opaque [ground], channel by channel as the screen blends them. */
    private fun Color.over(ground: Color) = Color(
        red = red * alpha + ground.red * (1 - alpha),
        green = green * alpha + ground.green * (1 - alpha),
        blue = blue * alpha + ground.blue * (1 - alpha),
    )

    /** WCAG's contrast ratio between two opaque sRGB colours. */
    private fun contrast(a: Color, b: Color): Double {
        fun channel(c: Float): Double = if (c <= 0.03928f) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        fun luminance(c: Color) = 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)
        val (la, lb) = luminance(a) to luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }
}
