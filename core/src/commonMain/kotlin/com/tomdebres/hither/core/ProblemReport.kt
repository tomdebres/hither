package com.tomdebres.hither.core

import io.ktor.http.encodeURLParameter

// Settings › Report a Problem: a problem with Hither itself, not with a title (that is an issue, which goes to the
// server's owner: rules/Issues.kt). The TV shows a QR code; the phone that scans it opens a form on Hither's public
// repository with these three fields filled in, and its owner writes the rest and sends it. Hither sends nothing.

/**
 * What the form is filled in with: Hither's [version], the [device]'s model and its [system]. The screen shows these three
 * and [link] carries them and nothing else about the TV, so what a person reads on it is what the form gets. It takes no
 * server, no account and no title, so none can reach the link.
 */
class ProblemReport(version: String, device: String, system: String) {
    val version: String = tidy(version)
    val device: String = tidy(device)
    val system: String = tidy(system)

    /** The form's address: `.github/ISSUE_TEMPLATE/problem.yml`, its fields filled in by their ids. */
    val link: String = FORM + listOf("version" to this.version, "device" to this.device, "system" to this.system)
        .filter { (_, value) -> value.isNotEmpty() }
        .joinToString("") { (field, value) -> "&$field=" + value.encodeURLParameter(spaceToPlus = true) } + IN_THE_BROWSER

    private companion object {
        /** The public repository, whatever the one Hither is built in is called. */
        const val FORM = "https://github.com/tomdebres/hither/issues/new?template=problem.yml"

        /**
         * GitHub's iPhone app takes an `issues/new` link and drops the form and its fields (407). Its rules for iOS leave a
         * link with a `tab` to the browser; the form's page has no tabs, and ignores it.
         */
        const val IN_THE_BROWSER = "&tab=1"

        /** A device names itself: one line of it, short enough that the code still reads from the sofa. */
        const val LONGEST = 40

        fun tidy(words: String): String {
            val cut = words.trim().split(Regex("\\s+")).joinToString(" ").take(LONGEST)
            // Never half a character (an emoji is two): the link would carry a question mark the screen does not show.
            return (if (cut.lastOrNull()?.isHighSurrogate() == true) cut.dropLast(1) else cut).trim()
        }
    }
}
