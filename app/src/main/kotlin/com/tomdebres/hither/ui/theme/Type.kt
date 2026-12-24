package com.tomdebres.hither.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Typography
import com.tomdebres.hither.R

/** One weight of the one variable file. Said outright: Compose doesn't set a variable font's weight from [weight] alone. */
private fun inter(weight: FontWeight) =
    Font(R.font.inter_variable, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

/** Inter, Seerr's typeface, on every word (Tom, 2026-12-23, DECISIONS 421). The logo has letters of its own. */
private val Inter = FontFamily(inter(FontWeight.Normal), inter(FontWeight.Medium), inter(FontWeight.SemiBold), inter(FontWeight.Bold))

/** This style in Inter, with Inter's own spacing unless told: tv-material's is Roboto's, and too loose on Inter. */
private fun TextStyle.inInter(spacing: TextUnit = 0.em, weight: FontWeight? = fontWeight) =
    copy(fontFamily = Inter, letterSpacing = spacing, fontWeight = weight)

/**
 * tv-material's type scale, its sizes and lines unchanged, in Inter: headings a little closer, the larger the more, and
 * semibold where tv-material has medium (a card's title, a chip).
 *
 * The one place a size or a typeface is set (`ThemeRulesTest`: neither anywhere else). The theme hands it to tv-material's
 * controls (`HitherTheme`); Hither's own words take the same styles through [HitherType].
 */
val HitherTypography = Typography().run {
    Typography(
        displayLarge = displayLarge.inInter(),
        displayMedium = displayMedium.inInter(),
        displaySmall = displaySmall.inInter(),
        headlineLarge = headlineLarge.inInter(),
        headlineMedium = headlineMedium.inInter(spacing = (-0.02).em),
        headlineSmall = headlineSmall.inInter(),
        titleLarge = titleLarge.inInter(spacing = (-0.01).em),
        titleMedium = titleMedium.inInter(spacing = (-0.01).em, weight = FontWeight.SemiBold),
        titleSmall = titleSmall.inInter(),
        bodyLarge = bodyLarge.inInter(),
        bodyMedium = bodyMedium.inInter(),
        bodySmall = bodySmall.inInter(),
        labelLarge = labelLarge.inInter(),
        labelMedium = labelMedium.inInter(),
        labelSmall = labelSmall.inInter(weight = FontWeight.SemiBold),
    )
}

/**
 * The styles Hither's screens draw their words in, each one of [HitherTypography]'s, so a screen names a role and never
 * a size (tvOS's `TextStylesTests` rule). Weights may change at a call site; sizes may not.
 */
object HitherType {
    /** A screen's largest words: the code to enter, a page that has nothing else (headlineMedium, 28 sp, bold). */
    val Display = HitherTypography.headlineMedium.copy(fontWeight = FontWeight.Bold)

    /** The least a title page's title shrinks to from [Display], to say a long title on two lines before it is cut (424). */
    val DisplayLeast = 18.sp

    /** A title: a pushed page's title, a dialog's, a state's words (titleLarge, 22 sp, bold). */
    val Title = HitherTypography.titleLarge.copy(fontWeight = FontWeight.Bold)

    /** A heading inside a page, a card's title (titleMedium, 16 sp, semibold). */
    val Subtitle = HitherTypography.titleMedium

    /** A request card's title on up to two lines: [Subtitle] in bold, set closer (403). */
    val Heading = HitherTypography.titleMedium.copy(fontWeight = FontWeight.Bold, lineHeight = 20.sp)

    /** A shelf's header, over captions of 14 sp: at [Heading]'s 16 it read as one of them from a sofa (Tom, 427). */
    val Shelf = Heading.copy(fontSize = 20.sp, lineHeight = 24.sp)

    /** Running words and controls' labels (bodyMedium, 14 sp). */
    val Body = HitherTypography.bodyMedium

    /** Smaller words: a year, a date, a hint (bodySmall, 12 sp). */
    val Caption = HitherTypography.bodySmall

    /** The smallest: a count, a chip (labelSmall, 11 sp, semibold; Android TV's floor is above 10, DECISIONS 11). */
    val Label = HitherTypography.labelSmall

    /**
     * The code a person reads across the room and types at plex.tv/link or approves in Jellyfin: displayLarge's face,
     * bold and spaced, at the 80 sp M8 chose for it (DECISIONS 238), the one size above tv-material's scale.
     */
    val Code = HitherTypography.displayLarge.copy(fontSize = 80.sp, lineHeight = 92.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.12.em)
}
