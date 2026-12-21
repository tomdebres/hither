package com.tomdebres.hither.core

import com.tomdebres.hither.core.model.PublicSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** The Seerr server an address turned out to be: the base URL to call from now on, and what it says about itself. */
data class FoundServer(val baseUrl: String, val settings: PublicSettings)

/**
 * Finds the Seerr server a typed address means (DECISIONS 400): every address [ServerAddress.candidates] reads in it is
 * asked for its public settings at once, and the most preferred that answers as a Seerr is it. Nothing secret is sent:
 * `settings/public` needs no session, and the password goes only to the address found, which the form shows.
 *
 * @param client a client for one base URL, with no session and no failure log of its own: candidates that are not there are
 *   expected. It is closed here.
 * @param failures where the one failure that is told is recorded (Settings › Diagnostics).
 */
class ServerFinder internal constructor(
    private val client: (String) -> SeerrClient,
    private val failures: FailureLog?,
    /** As long as any one address may take: a Seerr on a small box that has just woken is slow, not gone. */
    private val limitMillis: Long,
    /** What a preferred address gets once another has answered. */
    private val graceMillis: Long,
) {
    constructor(client: (String) -> SeerrClient, failures: FailureLog?) : this(client, failures, 10_000, 1_500)

    /**
     * The server [typed] means. When none of its addresses is a Seerr, the [SeerrException] that says most about why: a web
     * login in front, a certificate, something else answering there, or [SeerrException.Unreachable].
     */
    @Throws(SeerrException::class, CancellationException::class)
    suspend fun find(typed: String): FoundServer = withContext(Dispatchers.Default) { search(typed) }

    private suspend fun search(typed: String): FoundServer {
        val candidates = ServerAddress.candidates(typed)
        if (candidates.isEmpty()) throw SeerrException.NotSeerr()
        val answers = race(candidates)
        answers.firstNotNullOfOrNull { it.found }?.let { return it }
        val told = telling(answers.mapNotNull { it.failure }, exact = !ServerAddress.isLocalName(typed) || ServerAddress.isExact(typed))
        // A public name typed bare is asked over https alone. Whether it is there without encryption is worth saying, and
        // never acted on; after a certificate's fault it is not even asked, so nobody is led from one to the other.
        if (told !is SeerrException.WebLogin && told !is SeerrException.BadCertificate) {
            ServerAddress.withoutEncryption(typed)?.let { if (ask(it).found != null) throw recorded(SeerrException.OnlyHttp()) }
        }
        throw recorded(told)
    }

    private class Answer(val found: FoundServer? = null, val failure: SeerrException? = null)

    /** The candidates' answers in their order, without those still out when one was taken. */
    private suspend fun race(candidates: List<String>): List<Answer> = coroutineScope {
        val arrivals = Channel<Pair<Int, Answer>>(candidates.size)
        val asking = candidates.mapIndexed { i, baseUrl -> launch { arrivals.send(i to ask(baseUrl)) } }
        val answers = arrayOfNulls<Answer>(candidates.size)
        while (answers.any { it == null } && answers.none { it?.found != null }) arrivals.receive().let { (i, answer) -> answers[i] = answer }
        // One answered: those preferred to it get a moment more, not the whole wait for an address with nobody there.
        withTimeoutOrNull(graceMillis) {
            while (answers.take(answers.indexOfFirst { it?.found != null }.coerceAtLeast(0)).any { it == null }) {
                arrivals.receive().let { (i, answer) -> answers[i] = answer }
            }
        }
        asking.forEach { it.cancel() }
        answers.filterNotNull()
    }

    private suspend fun ask(baseUrl: String): Answer {
        val seerr = client(baseUrl)
        try {
            val settings = withTimeoutOrNull(limitMillis) { seerr.publicSettings() }
                ?: return Answer(failure = SeerrException.Unreachable(Exception("no answer in time")))
            // Another service's JSON decodes as settings with nothing in them.
            val seerrs = settings.initialized || settings.localLogin || settings.mediaServerLogin
            return if (seerrs) Answer(FoundServer(baseUrl, settings)) else Answer(failure = SeerrException.NotSeerr())
        } catch (e: SeerrException) {
            return Answer(failure = e)
        } finally {
            seerr.close()
        }
    }

    /**
     * The failure worth telling. For a home address typed with neither scheme nor port, most candidates are guesses: a
     * router's page or certificate on one of them says nothing about a Seerr that is off, so only a web login is told.
     */
    private fun telling(failures: List<SeerrException>, exact: Boolean): SeerrException {
        val worth: (SeerrException) -> Int = {
            when {
                it is SeerrException.WebLogin -> 5
                !exact -> 0
                it is SeerrException.BadCertificate -> 4
                it is SeerrException.HttpBlocked -> 3
                it is SeerrException.NeedsHttps -> 2
                it !is SeerrException.Unreachable -> 1
                else -> 0
            }
        }
        val best = failures.maxBy(worth)
        if (worth(best) > 0) return best
        return failures.firstOrNull { it is SeerrException.Unreachable } ?: SeerrException.Unreachable(best)
    }

    private fun recorded(e: SeerrException): SeerrException {
        when (e) {
            is SeerrException.Http -> failures?.record(FailureKind.HTTP, "GET", PUBLIC_SETTINGS, status = e.status)
            is SeerrException.Unreachable -> failures?.record(FailureKind.NETWORK, "GET", PUBLIC_SETTINGS, cause = e.cause?.let { it::class.simpleName })
            else -> failures?.record(FailureKind.UNEXPECTED, "GET", PUBLIC_SETTINGS)
        }
        return e
    }

    private companion object {
        const val PUBLIC_SETTINGS = "/settings/public"
    }
}
