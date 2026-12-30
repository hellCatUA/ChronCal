package org.onekash.kashcal.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Calendar

/** Tests the weekday letters above both month grids. In the small grid only they name a weekday. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(manifest = Config.NONE, sdk = [34], qualifiers = "uk-rUA-w384dp-h780dp-mdpi")
class MonthWeekdayLettersTest {

    @get:Rule
    val rule = createComposeRule()

    private lateinit var scheme: ColorScheme

    private fun show() {
        rule.setContent {
            MaterialTheme {
                scheme = MaterialTheme.colorScheme
                Column {
                    DayOfWeekHeaders(firstDayOfWeek = Calendar.MONDAY)
                    Box(Modifier.size(10.dp).testTag("first week"))
                }
            }
        }
        rule.waitForIdle()
    }

    private fun letters() = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text))
        .fetchSemanticsNodes().sortedBy { it.boundsInRoot.left }

    @Test
    fun `each day is one letter, read as its full name`() {
        show()

        assertEquals(listOf("П", "В", "С", "Ч", "П", "С", "Н"), letters().map { it.config[SemanticsProperties.Text].single().text })
        assertEquals(
            listOf("понеділок", "вівторок", "середа", "четвер", "пʼятниця", "субота", "неділя"),
            letters().map { it.config[SemanticsProperties.ContentDescription].single() },
        )
    }

    @Test
    fun `every letter looks the same, weekend included`() {
        show()

        for (node in letters()) {
            val layouts = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
            val style = layouts.single().layoutInput.style
            assertEquals(scheme.onSurface, style.color)
            assertEquals(FontWeight.SemiBold, style.fontWeight)
            assertEquals(11.sp, style.fontSize)
        }
    }

    @Test
    fun `the first week starts 24 dp below the letters' top`() {
        show()

        assertEquals(24f, rule.onNodeWithTag("first week").fetchSemanticsNode().boundsInRoot.top, 0.5f)
    }
}
