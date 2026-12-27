package org.onekash.kashcal

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.onekash.kashcal.testutil.resolveProjectRoot
import org.w3c.dom.Element

/**
 * Checks the app's name in every language. KashCal's updates bring new strings that say "KashCal",
 * and a merge takes them in without a conflict, so only a test notices.
 */
class BrandNameTest {

    @Test
    fun `no string calls this app KashCal`() {
        val wrong = stringFiles().flatMap { file ->
            strings(file)
                .filter { (name, text) -> name !in ABOUT_KASHCAL && KASHCAL_NAMES.any { it in text } }
                .map { (name, text) -> "${file.parentFile.name}/$name: $text" }
        }
        assertEquals("Write ChronCal, or list the string in ABOUT_KASHCAL", emptyList<String>(), wrong)
    }

    @Test
    fun `every language names the app ChronCal`() {
        val names = stringFiles().associate { it.parentFile.name to strings(it)["app_name"] }
        assertTrue("reads the language files, found ${names.size}", names.size > 60)
        assertEquals(emptyMap<String, String?>(), names.filterValues { it != "ChronCal" })
    }

    private fun stringFiles(): List<File> =
        File(resolveProjectRoot(), "app/src/main/res").listFiles { dir -> dir.name.startsWith("values") }.orEmpty()
            .map { File(it, "strings.xml") }
            .filter { it.exists() }

    /** The text of each string, plural and array in [file] by resource name. */
    private fun strings(file: File): Map<String, String> {
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement
        return (0 until root.childNodes.length).map(root.childNodes::item)
            .filterIsInstance<Element>()
            .associate { it.getAttribute("name") to it.textContent.trim() }
    }

    private companion object {
        /** KashCal's name, also as its Chinese translations write it. */
        val KASHCAL_NAMES = listOf("KashCal", "开序历", "開序曆")

        /** Strings that mean KashCal itself, the app ChronCal is built from. */
        val ABOUT_KASHCAL = setOf(
            "about_based_on",
            "about_help_detail",
            "about_support_title",
            "booking_card_body",
            "recap_support_detail",
        )
    }
}
