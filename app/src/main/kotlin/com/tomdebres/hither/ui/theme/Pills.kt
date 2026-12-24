package com.tomdebres.hither.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.isSpecified
import com.tomdebres.hither.core.model.MediaType
import com.tomdebres.hither.core.rules.BadgeKind
import com.tomdebres.hither.core.rules.StatusBadge
import com.tomdebres.hither.core.rules.chip

/** A pill's two colours: its fill, and words that read on it at 4.5:1 (`ThemeColoursTest`). [Tokens] names them. */
data class PillColours(val fill: Color, val words: Color)

/** The kind's pill (rule 4): a deep step of the status colour, with pale words. */
val BadgeKind.pill: PillColours
    get() = when (this) {
        BadgeKind.SUCCESS -> Tokens.PillSuccess
        BadgeKind.PRIMARY -> Tokens.PillPrimary
        BadgeKind.WARNING -> Tokens.PillWarning
        BadgeKind.DANGER -> Tokens.PillDanger
    }

/** What kind of title it is, as a pill: blue for a film, purple for a series. */
val MediaType.pill: PillColours
    get() = when (this) {
        MediaType.MOVIE -> Tokens.PillMovie
        MediaType.TV -> Tokens.PillSeries
    }

/** Words on their own colour with round ends, and no outline (beside a button a hard line reads as one). Never focused. */
@Composable
private fun Pill(words: String, colours: PillColours, modifier: Modifier = Modifier, spacing: TextUnit = TextUnit.Unspecified) {
    Box(modifier.background(colours.fill, CircleShape).padding(horizontal = 8.dp, vertical = 2.dp)) {
        val style = HitherType.Label.copy(color = colours.words, fontWeight = FontWeight.SemiBold)
        BasicText(words, style = if (spacing.isSpecified) style.copy(letterSpacing = spacing) else style, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * A status as a pill in its own words ("Pending", "4K Requested"): on a request's card and beside a title. A download
 * under way adds its episode and share. Tagged `status <words>`, as `StatusLabel` is.
 */
@Composable
fun StatusPill(badge: StatusBadge, modifier: Modifier = Modifier) {
    val progress = badge.progress
    val words = listOfNotNull(badge.text, progress?.episode, progress?.let { "${it.percent}%" }).joinToString(Formats.Separator)
    Pill(
        words,
        badge.kind.pill,
        modifier
            .testTag("status ${badge.text}")
            .then(if (progress != null) Modifier.semantics { stateDescription = "${progress.percent}%" } else Modifier),
    )
}

/**
 * "MOVIE" or "SERIES" as a pill, in Seerr's capitals and its wider spacing (DECISIONS 415), as the Apple TV's `KindChip`: on a
 * poster where its row mixes the two, and over a title. A status keeps its own case, as Seerr's do.
 */
@Composable
fun KindPill(type: MediaType, modifier: Modifier = Modifier) {
    Pill(type.chip.uppercase(), type.pill, modifier.testTag("kind ${type.chip}"), spacing = 0.05.em)
}

/**
 * An issue's status as a pill (403): Seerr's "Open" on the warning step, "Resolved" on the success step, as the
 * glyph's colours say them (tvOS draws `IssueStatusLabel`, a glyph and words). Tagged `issue status <words>`.
 */
@Composable
fun IssuePill(open: Boolean, words: String, modifier: Modifier = Modifier) {
    Pill(words, (if (open) BadgeKind.WARNING else BadgeKind.SUCCESS).pill, modifier.testTag("issue status $words"))
}
