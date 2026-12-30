package org.onekash.kashcal.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Fails when a screen tells weekends apart. Here Saturday and Sunday look like the other days, as
 * in Samsung Calendar on the owner's phone. KashCal paints them red, and a merge can bring that
 * back in one view and not in the others.
 */
class WeekendLookGuardTest {

    @Test
    fun `no screen asks whether a day is a weekend`() {
        val ui = File("src/main/kotlin/org/onekash/kashcal/ui")
        assertTrue("run from the app module", ui.isDirectory)

        val found = listOf("components", "screens").flatMap { File(ui, it).walkTopDown().toList() }
            .filter { it.extension == "kt" }
            .flatMap { file -> file.readLines().filter { Regex("""\bisWeekend\b""").containsMatchIn(it) }.map { "${file.name}: ${it.trim()}" } }
            // The helper stays for the printed week.
            .filterNot { it == "WeekViewUtils.kt: fun isWeekend(date: LocalDate): Boolean {" }

        assertEquals(emptyList<String>(), found)
    }
}
