package org.onekash.kashcal.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Fails when more code draws the page's color. That is black in the dark theme ([withBlackPage]),
 * so inside a sheet, a dialog or a card it shows as a hole. KashCal's own dark theme is grey, so
 * its releases bring such code without anyone noticing it there.
 *
 * When it fails, look where the code is shown. On a sheet or over a scrim use [raisedCard] for a
 * card, [fullSheet] or `surfaceContainerLow` for the sheet's own color, or no color at all. On the page the color
 * is right; then add the use to [allowed].
 */
class PageColorGuardTest {

    /** Uses that are right: on the page itself, or only asking how light the theme is. */
    private val allowed = mapOf(
        // On the page.
        "ui/components/EventFormSheet.kt" to 1,
        "ui/components/SwipeRevealRow.kt" to 1,
        "ui/components/hub/AccountHubScreen.kt" to 1,
        "ui/components/weekview/EventBlock.kt" to 1,
        "ui/components/weekview/WeekViewContent.kt" to 1,
        "ui/screens/HomeScreen.kt" to 4,
        "ui/screens/SettingsRoute.kt" to 1,
        "ui/screens/settings/SwipeableSubscriptionItem.kt" to 1,
        // Read for its lightness.
        "ui/components/QuickAddDialog.kt" to 1,
        "ui/components/kash/KashArt.kt" to 1,
        "ui/screens/settings/SubscriptionComponents.kt" to 1,
        // A dimmed part of a drawing, and a card shown only with KashCal's own offers.
        "ui/components/ShareAvailabilitySheet.kt" to 2,
        // Not shown: a picture of KashCal's booking page, and two pickers nothing calls.
        "ui/components/WhatsNewHeroes.kt" to 2,
        "ui/components/pickers/ExpandablePickerCard.kt" to 2,
        "ui/components/pickers/ReminderPicker.kt" to 1,
    )

    private val pageRole = Regex("""\b(colorScheme|colors|scheme)\s*\.\s*(surface|background|surfaceDim|surfaceContainerLowest)\b(?!\s*=)""")

    /** Material components that are filled with the page's color, or have a part that is, unless told otherwise. */
    private val filledWithPageColor =
        Regex("""(?<![\w.])(?:androidx\.compose\.material3\.)?(OutlinedCard|ListItem|\w*TabRow|Surface|TimeInput|TimePicker)\s*[({]""")

    private fun withoutComments(source: String): String =
        source.replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), "").replace(Regex("""//[^\n]*"""), "")

    /**
     * Returns the call's arguments without what is nested in them, a text's own color for one, when
     * an opening parenthesis is at [start], or "" for a bare lambda.
     */
    private fun argumentsAt(source: String, start: Int): String {
        val own = StringBuilder()
        var depth = 0
        if (source[start] == '(') for (i in start until source.length) {
            when (source[i]) {
                '(', '{' -> depth++
                ')', '}' -> if (--depth == 0) break
                else -> if (depth == 1) own.append(source[i])
            }
        }
        return own.toString()
    }

    private fun pageColorUses(source: String): Int {
        val code = withoutComments(source)
        val filled = filledWithPageColor.findAll(code).count { call ->
            val declared = code.substring(0, call.range.first).trimEnd().endsWith("fun")
            !declared && !Regex("""\b(color|colors|containerColor)\s*=""").containsMatchIn(argumentsAt(code, call.range.last))
        }
        return pageRole.findAll(code).count { it.value != "colors.background" } + filled
    }

    @Test
    fun `nothing new draws the page's color`() {
        val root = File("src/main/kotlin/org/onekash/kashcal")
        assertTrue("run from the app module", root.isDirectory)

        val found = root.walkTopDown()
            // Widgets have themes of their own, and the scheme itself names the roles.
            .filter { it.extension == "kt" && !it.path.contains("/widget/") && !it.path.contains("/ui/theme/") }
            .associate { it.relativeTo(root).path to pageColorUses(it.readText()) }
            .filterValues { it > 0 }

        assertEquals(allowed.toSortedMap().toString(), found.toSortedMap().toString())
    }

    @Test
    fun `nothing new lies under text in a faint accent container`() {
        val container = Regex("""\b(primary|secondary|tertiary)Container\s*\.\s*copy\s*\(""")
        val root = File("src/main/kotlin/org/onekash/kashcal")
        val found = root.walkTopDown()
            .filter { it.extension == "kt" && !it.path.contains("/widget/") && !it.path.contains("/ui/theme/") }
            .filter { container.containsMatchIn(withoutComments(it.readText())) }
            .map { it.relativeTo(root).path }.toList()

        // With a white or yellow accent white text can't be read on it in the dark theme.
        assertEquals("use accentTint", emptyList<String>(), found)
    }

    @Test
    fun `the search sees roles, default fills and comments apart`() {
        assertEquals(1, pageColorUses("Box(Modifier.background(MaterialTheme.colorScheme.surface))"))
        assertEquals(0, pageColorUses("Box(Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow))"))
        assertEquals(1, pageColorUses("OutlinedCard(modifier = Modifier.fillMaxWidth()) { Text(\"a\") }"))
        assertEquals(0, pageColorUses("ListItem(headlineContent = { Text(\"a\") }, colors = ListItemDefaults.colors(containerColor = Color.Transparent))"))
        assertEquals(0, pageColorUses("// Surface(\n/* colorScheme.surface */"))
        assertEquals(1, pageColorUses("ListItem(headlineContent = { Text(\"a\", color = Color.Red) }, modifier = Modifier)"))
        assertEquals(1, pageColorUses("OutlinedCard(border = BorderStroke(1.dp, color = Color.Red)) { }"))
    }
}
