package com.tomdebres.hither.core

import com.tomdebres.hither.core.rules.ImageSource
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.plugins.cookies.CookiesStorage

/**
 * The HTTP engine on tvOS: Ktor's Darwin engine, Apple's URLSession underneath. Ktor gives the
 * URLSession no cookie storage of its own, so the client's ([SessionCookies] over the Keychain) is the
 * only place a session lives and forgetting it signs the device out; `DarwinSessionTest` goes red if
 * that ever changes. The Darwin engine has no connect timeout: the client's request timeout applies.
 */
fun darwinEngine(): HttpClientEngine = Darwin.create {
    // Nothing a server answers is written to the device's disk: with Apple's own cache the answers outlived a sign-out
    // (DECISIONS 438).
    configureSession { setURLCache(null) }
}

/**
 * A [SeerrClient] for [baseUrl] on tvOS: the Darwin engine and the given cookie storage. [tmdbImages] is TMDB's image
 * server ([ImageSource.TMDB_IMAGES]) in every release build; a debug build's test may name fake-seerr's stand-in.
 */
fun darwinSeerrClient(
    baseUrl: String,
    cookies: CookiesStorage,
    failures: FailureLog? = null,
    tmdbImages: String = ImageSource.TMDB_IMAGES,
): SeerrClient = SeerrClient(darwinEngine(), baseUrl, cookies, failures, tmdbImages)

/**
 * A search of the home network on tvOS ([ServerSearch]). [places] are asked instead when given: a debug build's test names its
 * own servers, so a test run never asks the network it is on.
 */
fun darwinServerSearch(places: List<String>? = null): ServerSearch = ServerSearch(::darwinEngine, places ?: ServerSearch.places(homeNetworks()))

/** The session's cookies for [baseUrl], kept in the Keychain ([KeychainVault]) between launches. */
fun keychainCookies(baseUrl: String, service: String = KeychainVault.SERVICE): SessionCookies =
    SessionCookies(baseUrl, KeychainVault(account = baseUrl, service = service))
