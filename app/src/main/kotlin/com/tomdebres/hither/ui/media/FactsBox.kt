package com.tomdebres.hither.ui.media

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.tomdebres.hither.R
import com.tomdebres.hither.core.model.Ratings
import com.tomdebres.hither.core.rules.Fact
import com.tomdebres.hither.core.rules.FactKind
import com.tomdebres.hither.core.rules.MediaPage
import com.tomdebres.hither.core.rules.RatingKind
import com.tomdebres.hither.core.rules.RatingScore
import com.tomdebres.hither.core.rules.StreamingService
import com.tomdebres.hither.core.rules.ratingScores
import com.tomdebres.hither.ui.components.ReportRecomposition
import com.tomdebres.hither.ui.theme.Formats
import com.tomdebres.hither.ui.theme.HitherType
import com.tomdebres.hither.ui.theme.Metrics
import com.tomdebres.hither.ui.theme.StatusLabel
import com.tomdebres.hither.ui.theme.Tokens
import java.util.Locale

/** A streaming service's logo, decoded at the size it is drawn. */
private const val LOGO_PX = 40

private val BoxShape = RoundedCornerShape(10.dp)

/**
 * Everything the page knows about its title, in a box at the first screen's right (424): the scores with
 * their sources' marks, Seerr's facts a row each, the seasons that cannot be asked for with their status (`seasonRuns`),
 * and where it streams. **It takes no focus**, and is on the screen whole as the page opens: nothing here is said only
 * further down, where a title with no shelves could not be scrolled to it.
 */
@Composable
internal fun FactsBox(page: MediaPage, ratings: Ratings?, modifier: Modifier = Modifier) {
    ReportRecomposition("media facts")
    val scores = ratingScores(ratings, page.voteAverage, page.voteCount)
    val runs = remember(page) { seasonRuns(seasonsAtRest(page)) }
    val rows = buildList<@Composable () -> Unit> {
        if (scores.isNotEmpty()) add { Scores(scores) }
        page.facts.forEach { fact -> add { FactRow(fact.name, if (fact.name in NAME_LISTS) shortNames(fact.value) else factValue(fact)) } }
        runs.forEach { run -> add { SeasonRunRow(run) } }
        if (page.streaming.isNotEmpty()) add { StreamingRow(page.streaming) }
    }
    if (rows.isEmpty()) return
    Column(
        modifier
            .width(Metrics.FactsWidth)
            .clip(BoxShape)
            .background(Tokens.Background.copy(alpha = FACTS_FILL))
            .border(1.dp, Tokens.Surface, BoxShape)
            .testTag("media facts"),
    ) {
        rows.forEachIndexed { index, row ->
            if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Tokens.Surface))
            row()
        }
    }
}

/** The box's own shade over the backdrop, which is at its clearest there: grey words read on it over white (`ThemeColoursTest`). */
internal const val FACTS_FILL = 0.84f

private val RowPadding = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 6.dp)

/** A fact: its name at the left, its value at the right, wrapping. */
@Composable
private fun FactRow(name: String, value: String) {
    Row(RowPadding.testTag("fact $name")) {
        RowName(name)
        BasicText(
            value,
            style = HitherType.Caption.copy(color = Tokens.TextSecondary, textAlign = TextAlign.End),
            // room for three long names at larger text: [shortNames] is what keeps a list short, with no name cut
            maxLines = 7,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

/** The facts that are lists of names (core's `MediaFacts`), and can be any length. */
private val NAME_LISTS = setOf("Production Countries", "Studios", "Networks")

/** How many names a list says before it counts the rest: Seerr's own three, and all four where there are four. */
private const val NAMES_SHOWN = 3

/** Between two names, not before a company's own ending ("Example Pictures, Inc."). */
private val NameBreak = Regex(""", (?!(?:Inc|Ltd|LLC|LLP|L\.P|LP|Co|Corp|GmbH|S\.A|S\.L)\b)""")

/**
 * A list of names as the box says it (425): "RT Features, Leone Film Group, Keep Your Head Productions +9". Twelve studios
 * in full made the box half as tall again as the poster, and pushed the first shelf off the screen.
 */
internal fun shortNames(value: String): String {
    val names = value.split(NameBreak)
    if (names.size <= NAMES_SHOWN + 1) return value
    // the count never stands alone on a line
    return names.take(NAMES_SHOWN).joinToString(", ") + "\u00A0+${names.size - NAMES_SHOWN}"
}

@Composable
private fun RowName(name: String) {
    BasicText(name, style = HitherType.Caption.copy(color = Tokens.Text, fontWeight = FontWeight.SemiBold), modifier = Modifier.widthIn(max = 150.dp))
    Spacer(Modifier.width(12.dp))
}

/**
 * A fact's value as Hither writes it (`Formats`, A1): a date as every date ("Sep 16, 2026"), money in whole dollars, a
 * runtime as "45 min", a language by its name; anything else, or a value that is not what its kind says, as given.
 */
internal fun factValue(fact: Fact): String = when (fact.kind) {
    FactKind.TEXT -> Formats.runtimeIn(fact.value)
    FactKind.DATE -> Formats.day(fact.value) ?: fact.value
    FactKind.MONEY -> fact.value.toLongOrNull()?.let(Formats::money) ?: fact.value
    FactKind.LANGUAGE -> Locale.forLanguageTag(fact.value).getDisplayLanguage(Locale.ENGLISH).ifBlank { fact.value }
}

/** Seasons at rest, as a fact: their name ("Season 1", "Seasons 2–4"), then each copy's status, glyph and word. */
@Composable
private fun SeasonRunRow(run: SeasonRun) {
    val name = when {
        run.first == 0 -> stringResource(R.string.specials)
        run.first == run.last -> stringResource(R.string.season_n, run.first)
        else -> stringResource(R.string.seasons_range, run.first, run.last)
    }
    Row(RowPadding.testTag("fact $name"), verticalAlignment = Alignment.CenterVertically) {
        RowName(name)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            // beside a long name at larger text, or with a download's progress, it wraps as every fact does
            run.line.badges.forEach { StatusLabel(it, style = HitherType.Caption.copy(textAlign = TextAlign.End), maxLines = 3) }
        }
    }
}

/** "Currently Streaming On", the last row: each service's logo (core's `imageUrl`), and its name. */
@Composable
private fun StreamingRow(services: List<StreamingService>) {
    val context = LocalContext.current
    Column(RowPadding.testTag("media streaming"), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        BasicText(stringResource(R.string.streaming_on), style = HitherType.Caption.copy(color = Tokens.Text, fontWeight = FontWeight.SemiBold))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            services.forEach { service ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    val logo = remember(service.logo, context) {
                        service.logo?.let { ImageRequest.Builder(context).data(it).size(LOGO_PX, LOGO_PX).build() }
                    }
                    Box(Modifier.size(20.dp).clip(RoundedCornerShape(4.dp)).background(Tokens.Placeholder)) {
                        if (logo != null) AsyncImage(model = logo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                    BasicText(service.name, style = HitherType.Caption.copy(color = Tokens.TextSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** The scores across the box's top: Rotten Tomatoes' critics and audience, IMDb's and TMDB's, each by its source's mark. */
@Composable
private fun Scores(scores: List<RatingScore>) {
    // Four fit on a line; at the TV's larger text sizes they take two.
    FlowRow(
        Modifier.fillMaxWidth().heightIn(min = 36.dp).padding(horizontal = 6.dp, vertical = 6.dp).testTag("media ratings"),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        scores.forEach { score ->
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painterResource(mark(score.kind)),
                    contentDescription = markName(score.kind),
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier.width(markWidth(score.kind)),
                )
                BasicText(
                    score.value,
                    style = HitherType.Caption.copy(color = Tokens.Text, fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    modifier = Modifier.testTag("rating ${score.kind}"),
                )
            }
        }
    }
}

private fun mark(kind: RatingKind): Int = when (kind) {
    RatingKind.RT_FRESH -> R.drawable.rating_rt_fresh
    RatingKind.RT_ROTTEN -> R.drawable.rating_rt_rotten
    RatingKind.RT_UPRIGHT -> R.drawable.rating_rt_upright
    RatingKind.RT_SPILLED -> R.drawable.rating_rt_spilled
    RatingKind.IMDB -> R.drawable.rating_imdb
    RatingKind.TMDB -> R.drawable.tmdb_logo
}

/** Seerr's marks share a width; at ten feet the wide ones (IMDb, TMDB) get more, to stay legible. */
private fun markWidth(kind: RatingKind) = when (kind) {
    RatingKind.IMDB -> 28.dp
    RatingKind.TMDB -> 36.dp
    else -> 18.dp
}

/** What TalkBack calls each score (tvOS's names). */
private fun markName(kind: RatingKind): String = when (kind) {
    RatingKind.RT_FRESH, RatingKind.RT_ROTTEN -> "Rotten Tomatoes"
    RatingKind.RT_UPRIGHT, RatingKind.RT_SPILLED -> "Rotten Tomatoes audience"
    RatingKind.IMDB -> "IMDb"
    RatingKind.TMDB -> "TMDB"
}
