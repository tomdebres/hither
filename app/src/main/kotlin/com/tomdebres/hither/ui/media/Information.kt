package com.tomdebres.hither.ui.media

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.tomdebres.hither.R
import com.tomdebres.hither.core.model.MediaType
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
import com.tomdebres.hither.ui.theme.ShelfTitle
import com.tomdebres.hither.ui.theme.StatusLabel
import com.tomdebres.hither.ui.theme.Tokens
import java.util.Locale

/** Information's columns across the page. */
private const val COLUMNS = 4

/** A streaming service's logo, decoded at the size it is drawn. */
private const val LOGO_PX = 44

/**
 * Information, laid out as the Apple TV app's, at a title page's foot and read at rest: **it takes no focus** (the review's
 * part 6 for tvOS; Seerr's facts box was a stop of its own). The facts the first screen does not say ([heroFacts]) in
 * columns, each fact's name over its value, the seasons that cannot be asked for with their status
 * (tvOS's D2: the rest fold in here), and where the title streams. The page brings it into view with its last shelf
 * (`section`'s foot).
 */
@Composable
internal fun Information(page: MediaPage, modifier: Modifier = Modifier) {
    ReportRecomposition("media information")
    val said = remember(page) { heroFacts(page).map { it.fact } }
    val runs = remember(page) { seasonRuns(seasonsAtRest(page)) }
    val cells: List<@Composable () -> Unit> = buildList {
        page.facts.filter { it !in said }.forEach { fact -> add { FactCell(fact.name, factValue(fact)) } }
        runs.forEach { run -> add { SeasonRunCell(run) } }
        if (page.streaming.isNotEmpty()) add { StreamingCell(page.streaming) }
    }
    if (cells.isEmpty()) return
    Column(modifier.testTag("media information")) {
        ShelfTitle(stringResource(R.string.information))
        Column(
            Modifier.padding(horizontal = Metrics.SideMargin),
            verticalArrangement = Arrangement.spacedBy(Metrics.InfoRowGap),
        ) {
            // Four columns, row by row; built whole (a lazy grid would leave an unseen part empty).
            cells.chunked(COLUMNS).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(Metrics.InfoGap)) {
                    row.forEach { cell -> Box(Modifier.width(Metrics.InfoColumn)) { cell() } }
                }
            }
        }
    }
}

/** A fact's name, in Caption, secondary, over its value. */
@Composable
private fun FactCell(name: String, value: String) {
    Column(Modifier.fillMaxWidth().testTag("fact $name"), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        BasicText(name, style = HitherType.Caption.copy(color = Tokens.TextSecondary, fontWeight = FontWeight.SemiBold))
        BasicText(value, style = HitherType.Body.copy(color = Tokens.Text))
    }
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

/** Seasons at rest, as a fact: their name ("Season 1", "Seasons 2–4") over each copy's status, glyph and word. */
@Composable
private fun SeasonRunCell(run: SeasonRun) {
    val name = when {
        run.first == 0 -> stringResource(R.string.specials)
        run.first == run.last -> stringResource(R.string.season_n, run.first)
        else -> stringResource(R.string.seasons_range, run.first, run.last)
    }
    Column(Modifier.fillMaxWidth().testTag("fact $name"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BasicText(name, style = HitherType.Caption.copy(color = Tokens.TextSecondary, fontWeight = FontWeight.SemiBold))
        run.line.badges.forEach { StatusLabel(it, style = HitherType.Body) }
    }
}

/** "Currently Streaming On", a fact of its own: each service's logo (core's `imageUrl`), and its name. */
@Composable
private fun StreamingCell(services: List<StreamingService>) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().testTag("media streaming"), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        BasicText(stringResource(R.string.streaming_on), style = HitherType.Caption.copy(color = Tokens.TextSecondary, fontWeight = FontWeight.SemiBold))
        services.forEach { service ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                val logo = remember(service.logo, context) {
                    service.logo?.let { ImageRequest.Builder(context).data(it).size(LOGO_PX, LOGO_PX).build() }
                }
                Box(Modifier.size(22.dp).clip(RoundedCornerShape(4.dp)).background(Tokens.Placeholder)) {
                    if (logo != null) AsyncImage(model = logo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                BasicText(service.name, style = HitherType.Body.copy(color = Tokens.Text))
            }
        }
    }
}

/**
 * The scores as one line of words on the first screen (403; Seerr's marks in a box until then): Rotten Tomatoes' critics
 * and audience, IMDb's and TMDB's, each name in grey and its score in white. The line keeps its place while they are on
 * their way ([ratings] comes after the page), so the buttons under it never move.
 */
@Composable
internal fun ScoresLine(page: MediaPage, ratings: Ratings?, modifier: Modifier = Modifier) {
    val scores = ratingScores(ratings, page.voteAverage, page.voteCount)
    Row(
        modifier.height(Metrics.ScoresLine).testTag("media ratings"),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        scores.forEach { score ->
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                val said = markName(score.kind)
                BasicText(
                    scoreName(score.kind),
                    style = HitherType.Caption.copy(color = Tokens.TextSecondary, fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    modifier = Modifier.semantics { contentDescription = said },
                )
                BasicText(
                    score.value,
                    style = HitherType.Body.copy(color = Tokens.Text, fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    modifier = Modifier.testTag("rating ${score.kind}"),
                )
            }
        }
    }
}

/** A score's short name on the line. */
@Composable
private fun scoreName(kind: RatingKind): String = when (kind) {
    RatingKind.RT_FRESH, RatingKind.RT_ROTTEN -> stringResource(R.string.score_critics)
    RatingKind.RT_UPRIGHT, RatingKind.RT_SPILLED -> stringResource(R.string.score_audience)
    RatingKind.IMDB -> "IMDb"
    RatingKind.TMDB -> "TMDB"
}

/** What TalkBack calls each score (tvOS's names). */
private fun markName(kind: RatingKind): String = when (kind) {
    RatingKind.RT_FRESH, RatingKind.RT_ROTTEN -> "Rotten Tomatoes"
    RatingKind.RT_UPRIGHT, RatingKind.RT_SPILLED -> "Rotten Tomatoes audience"
    RatingKind.IMDB -> "IMDb"
    RatingKind.TMDB -> "TMDB"
}

/** A fact on the first screen: its name and value, and the page's own [fact] it says (Information then leaves it out). */
internal data class HeroFact(val name: String, val value: String, val fact: Fact? = null)

/** The collection's fact has no name of its own from core: the caller words it. */
internal const val COLLECTION_FACT = "collection"

/**
 * The first screen's facts, four at most: who made it (core's first of the crew: the director, a series' creator), its
 * date, then for a film what it cost (the last of core's money facts, after the revenue) and its collection, for a series
 * its next date and its language.
 */
internal fun heroFacts(page: MediaPage): List<HeroFact> {
    fun of(fact: Fact) = HeroFact(fact.name, factValue(fact), fact)
    val dates = page.facts.filter { it.kind == FactKind.DATE }
    val film = page.type == MediaType.MOVIE
    return buildList {
        page.crew.firstOrNull()?.let { add(HeroFact(it.job, it.name)) }
        dates.firstOrNull()?.let { add(of(it)) }
        if (film) {
            page.facts.lastOrNull { it.kind == FactKind.MONEY }?.let { add(of(it)) }
            page.collection?.let { add(HeroFact(COLLECTION_FACT, it.name)) }
        } else {
            dates.getOrNull(1)?.let { add(of(it)) }
            page.facts.firstOrNull { it.kind == FactKind.LANGUAGE }?.let { add(of(it)) }
        }
    }.take(4)
}

/** [heroFacts] side by side: each name in grey over its value, read and never focused. */
@Composable
internal fun HeroFacts(page: MediaPage, modifier: Modifier = Modifier) {
    val facts = remember(page) { heroFacts(page) }
    if (facts.isEmpty()) return
    Row(modifier.testTag("media facts"), horizontalArrangement = Arrangement.spacedBy(Metrics.InfoGap)) {
        facts.forEach { fact ->
            val name = if (fact.name == COLLECTION_FACT) stringResource(R.string.collection) else fact.name
            Column(Modifier.width(Metrics.HeroFact)) {
                BasicText(name, style = HitherType.Caption.copy(color = Tokens.TextSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(
                    fact.value,
                    style = HitherType.Body.copy(color = Tokens.Text, fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
