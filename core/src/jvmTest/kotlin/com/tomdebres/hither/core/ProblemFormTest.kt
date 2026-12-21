package com.tomdebres.hither.core

import io.ktor.http.Url
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The link [ProblemReport] makes against the form it opens, `.github/ISSUE_TEMPLATE/problem.yml`, read as a file: GitHub
 * drops a field it does not know without a word, so a renamed id would only show as an empty field on someone's phone.
 */
class ProblemFormTest {
    private val url = Url(ProblemReport("0.7.1 (17)", "NVIDIA SHIELD Android TV", "Android 11").link)
    private val file = File("../.github/ISSUE_TEMPLATE", url.parameters["template"]!!)

    /** Each of the form's elements: its type and its id. */
    private val elements: List<Pair<String, String?>> by lazy {
        file.readText().split(Regex("(?m)^ {2}- type: ")).drop(1).map { element ->
            element.lineSequence().first().trim() to Regex("(?m)^ {4}id: (\\S+)").find(element)?.groupValues?.get(1)
        }
    }

    @Test
    fun everyFieldTheLinkFillsIsATextInputOfTheForm() {
        assertTrue("the form the link names: ${file.path}", file.isFile)
        val filled = url.parameters.names() - "template" - "tab"
        assertEquals(setOf("version", "device", "system"), filled)
        // A link fills text fields only: a dropdown of the same id would stay empty.
        assertEquals("the inputs are what the link fills", filled, elements.filter { it.first == "input" }.map { it.second }.toSet())
    }

    @Test
    fun theFormSaysItIsPublicBeforeItAsks() {
        assertEquals("the warning is the form's first element", "markdown", elements.first().first)
        val warning = file.readText().substringAfter("- type: markdown").substringBefore("- type:")
        for (words in listOf("Anyone can read this report", "server addresses", "email addresses", "passwords")) {
            assertTrue("\"$words\" in the warning: $warning", words in warning)
        }
    }
}
