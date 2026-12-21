package com.tomdebres.hither.ui.media

import com.tomdebres.hither.core.model.MediaType
import com.tomdebres.hither.core.model.PublicSettings
import com.tomdebres.hither.core.model.User
import com.tomdebres.hither.core.rules.CollectionCard
import com.tomdebres.hither.core.rules.CrewLine
import com.tomdebres.hither.core.rules.Fact
import com.tomdebres.hither.core.rules.FactKind
import com.tomdebres.hither.core.rules.MediaPage
import com.tomdebres.hither.core.rules.RequestOptions
import org.junit.Assert.assertEquals
import org.junit.Test

/** Which facts the title page's first screen says (DECISIONS 403); Information leaves those out. */
class HeroFactsTest {
    private val status = Fact("Status", "Released")
    private val released = Fact("Release Date", "2026-11-03", FactKind.DATE)
    private val revenue = Fact("Revenue", "400290973", FactKind.MONEY)
    private val budget = Fact("Budget", "75000000", FactKind.MONEY)
    private val language = Fact("Original Language", "en", FactKind.LANGUAGE)

    @Test
    fun aFilmSaysWhoMadeItWhenItsBudgetAndItsCollection() {
        val facts = heroFacts(
            page(
                MediaType.MOVIE,
                listOf(status, released, revenue, budget, language),
                crew = listOf(CrewLine("Director", "Robin Example", 1), CrewLine("Writer", "Sasha Example", 1)),
                collection = CollectionCard(1, "Example Collection", null),
            ),
        )
        assertEquals(listOf("Director", "Release Date", "Budget", COLLECTION_FACT), facts.map { it.name })
        assertEquals(listOf("Robin Example", factValue(released), factValue(budget), "Example Collection"), facts.map { it.value })
        // the page's own facts among them, which Information then leaves out; not the crew's or the collection's
        assertEquals(listOf(null, released, budget, null), facts.map { it.fact })
    }

    @Test
    fun aSeriesSaysItsCreatorItsTwoDatesAndItsLanguage() {
        val first = Fact("First Air Date", "2003-01-26", FactKind.DATE)
        val next = Fact("Next Air Date", "2026-12-21", FactKind.DATE)
        val facts = heroFacts(page(MediaType.TV, listOf(status, first, next, language), crew = listOf(CrewLine("Creator", "Robin Example", 1))))
        assertEquals(listOf("Creator", "First Air Date", "Next Air Date", "Original Language"), facts.map { it.name })
        assertEquals("English", facts.last().value)
    }

    @Test
    fun whatTheTitleLacksIsLeftOut() {
        assertEquals(listOf("Release Date"), heroFacts(page(MediaType.MOVIE, listOf(status, released, language))).map { it.name })
        assertEquals(emptyList<HeroFact>(), heroFacts(page(MediaType.TV, listOf(status))))
    }

    private fun page(type: MediaType, facts: List<Fact>, crew: List<CrewLine> = emptyList(), collection: CollectionCard? = null) =
        MediaPage(
            type = type, tmdbId = 7, title = "A title", year = "2026", poster = null, backdrop = null,
            certification = null, attributes = emptyList(), tagline = null, overview = null, facts = facts, crew = crew,
            badges = emptyList(), buttons = emptyList(), options = RequestOptions.NONE, cast = emptyList(),
            seasons = emptyList(), media = null, settings = PublicSettings(), user = User(id = 8), collection = collection,
        )
}
