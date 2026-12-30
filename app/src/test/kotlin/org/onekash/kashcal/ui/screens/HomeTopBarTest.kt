package org.onekash.kashcal.ui.screens

import androidx.activity.ComponentActivity
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.onekash.kashcal.ui.components.TopBarTitleFormatter
import org.onekash.kashcal.ui.components.monthTitle
import org.onekash.kashcal.ui.components.weekview.WeekViewUtils
import org.onekash.kashcal.ui.theme.KashCalTheme
import org.onekash.kashcal.ui.viewmodels.HomeUiState
import org.onekash.kashcal.ui.viewmodels.ViewMode
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

/**
 * Drives the real home screen to check its top bar: the menu, the month, search and today in
 * Samsung Calendar's order and places, titles too long for the bar, and the way to the account
 * hub, which runs through the drawer. mdpi, so 1dp is 1px, and as wide as the owner's phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(manifest = Config.NONE, sdk = [34], qualifiers = "en-rUS-w384dp-h780dp-mdpi")
class HomeTopBarTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.now()
    private val drawer = DrawerState(DrawerValue.Closed)
    private var state by mutableStateOf(HomeUiState())
    private val shownViews = mutableListOf<ViewMode>()
    private var textColor = Color.Unspecified
    private var badgeColor = Color.Unspecified

    private fun stateOf(month: LocalDate = today, viewMode: ViewMode = ViewMode.MONTH) = HomeUiState(
        viewMode = viewMode,
        viewingYear = month.year,
        viewingMonth = month.monthValue - 1,
        selectedDate = month.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(),
        weekViewPagerPosition = if (viewMode == ViewMode.DAY) WeekViewUtils.CENTER_DAY_PAGE else 0,
    )

    private fun show(
        month: LocalDate = today,
        viewMode: ViewMode = ViewMode.MONTH,
        invites: Int = 0,
        fontScale: Float = 1f,
        onSearchClick: () -> Unit = {},
        onGoToToday: () -> Unit = {},
    ) {
        state = stateOf(month, viewMode)
        rule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.FontScale(fontScale)) {
                KashCalTheme {
                    textColor = MaterialTheme.colorScheme.onSurface
                    badgeColor = MaterialTheme.colorScheme.error
                    HomeScreen(
                        uiState = state,
                        drawerState = drawer,
                        pendingInvitesCount = invites,
                        onDateSelected = {},
                        onGoToToday = onGoToToday,
                        onSetViewingMonth = { _, _ -> },
                        onClearNavigateToToday = {},
                        onClearNavigateToMonth = {},
                        onSearchClick = onSearchClick,
                        onViewSelect = { shownViews += it },
                        hubMakeItYours = {},
                    )
                }
            }
        }
        rule.waitForIdle()
    }

    private fun button(description: String): Rect =
        rule.onNodeWithContentDescription(description).fetchSemanticsNode().boundsInRoot

    private fun title(text: String): SemanticsNode = rule.onNodeWithText(text).fetchSemanticsNode()

    private fun layoutOf(node: SemanticsNode): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
        return layouts.single()
    }

    /** How wide [node]'s letters are drawn; its style keeps the asked size when they are shrunk. */
    private fun drawnWidth(node: SemanticsNode): Float = layoutOf(node).let { it.getLineRight(0) - it.getLineLeft(0) }

    /** How wide [text] is in semibold letters of [size] sp with all the room it wants. */
    private fun naturalWidth(text: String, size: Int, fontScale: Float = 1f): Float =
        TextMeasurer(createFontFamilyResolver(rule.activity), Density(1f, fontScale), LayoutDirection.Ltr)
            .measure(text, TextStyle(fontSize = size.sp, fontWeight = FontWeight.SemiBold))
            .let { it.getLineRight(0) - it.getLineLeft(0) }

    @Test
    fun `the menu, the month, search and today sit where Samsung Calendar has them`() {
        show()

        assertEquals("menu", 36f, button("Open drawer").center.x, 1f)
        val month = title(monthTitle(today, today)).boundsInRoot
        assertEquals("month", 62f, month.left, 1.5f)
        val search = button("Search")
        assertEquals("search", 306f, search.center.x, 1f)
        val goToToday = button("Go to today")
        assertEquals("today", 348f, goToToday.center.x, 1f)
        assertTrue("$month, $search, $goToToday", month.right <= search.left && search.right <= goToToday.left)
    }

    @Test
    fun `search and today do their work`() {
        var searches = 0
        var todays = 0
        show(onSearchClick = { searches++ }, onGoToToday = { todays++ })

        rule.onNodeWithContentDescription("Search").performClick()
        rule.onNodeWithContentDescription("Go to today").performClick()

        assertEquals(1 to 1, searches to todays)
    }

    @Test
    fun `the month is in 24 sp semibold letters`() {
        show()

        val month = monthTitle(today, today)
        assertEquals(naturalWidth(month, 24), drawnWidth(title(month)), 1f)
    }

    @Test
    fun `a larger font enlarges the month in full while there is room`() {
        val may = LocalDate.of(today.year, 5, 1)
        show(may, fontScale = 1.3f)

        assertEquals(naturalWidth("May", 24, fontScale = 1.3f), drawnWidth(title("May")), 1f)
    }

    @Test
    fun `the Day view's date is in 20 sp letters, a size that fits every date`() {
        show(viewMode = ViewMode.DAY)

        val date = TopBarTitleFormatter.format(ViewMode.DAY, today.year, 0, WeekViewUtils.CENTER_DAY_PAGE, 0, "", today = today)
        assertEquals(naturalWidth(date, 20), drawnWidth(title(date)), 1f)
    }

    /** Checks [month]'s title is whole and ends before the search button. */
    private fun assertTitleWhole(month: LocalDate) {
        val node = title(monthTitle(month, today))
        val layout = layoutOf(node)
        assertEquals("lines", 1, layout.lineCount)
        assertFalse("cut short", layout.isLineEllipsized(0))
        assertTrue("${node.boundsInRoot} before ${button("Search")}", node.boundsInRoot.right <= button("Search").left)
    }

    @Test
    fun `the longest title with a year stays whole beside the buttons`() {
        val month = LocalDate.of(today.year + 1, 9, 1)
        show(month)

        assertTitleWhole(month)
    }

    @Test
    @Config(qualifiers = "en-rUS-w320dp-h640dp-mdpi")
    fun `on a narrow phone with a larger font the title gets smaller letters instead of being cut`() {
        val month = LocalDate.of(today.year + 1, 9, 1)
        show(month, fontScale = 1.3f)

        assertTitleWhole(month)
        assertTrue(drawnWidth(title(monthTitle(month, today))) < naturalWidth(monthTitle(month, today), 24, fontScale = 1.3f) - 5)
    }

    @Test
    @Config(qualifiers = "en-rUS-w320dp-h640dp-mdpi")
    fun `a title too wide for the bar leaves the arrow beside it its place`() {
        show(viewMode = ViewMode.DAY, fontScale = 2f)

        val date = TopBarTitleFormatter.format(ViewMode.DAY, today.year, 0, WeekViewUtils.CENTER_DAY_PAGE, 0, "", today = today)
        assertTrue("the date is shrunk", drawnWidth(title(date)) < naturalWidth(date, 20, fontScale = 2f) - 5)
        // The arrow is 24 dp wide, 2 dp from the title, inside the row that folds the week strip.
        val text = rule.onNodeWithText(date, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val row = rule.onNode(SemanticsMatcher("folds the strip") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Hide week bar" })
            .fetchSemanticsNode().boundsInRoot
        assertEquals(26f, row.right - text.right, 1f)
        assertTrue("$row before ${button("Search")}", row.right <= button("Search").left)
    }

    /** The pixel nearest to the text's color within [reach] px of a point of the screen. */
    private fun darkest(x: Float, y: Float, reach: Int): Color {
        val pixels = rule.onRoot().captureToImage().toPixelMap()
        val found = (-reach..reach).flatMap { dy -> (-reach..reach).map { dx -> pixels[x.toInt() + dx, y.toInt() + dy] } }
        return found.minBy { it.red + it.green + it.blue }
    }

    @Test
    fun `search and today are drawn in the text's own color`() {
        show()

        val search = button("Search").center
        val goToToday = button("Go to today").center
        // The left edge of the today mark's page is 9.4 dp from its middle.
        for ((what, pixel) in listOf("search" to darkest(search.x, search.y, 12), "today's page" to darkest(goToToday.x - 9.4f, goToToday.y, 1))) {
            assertEquals("$what is $pixel", 0f, maxOf(abs(pixel.red - textColor.red), abs(pixel.green - textColor.green), abs(pixel.blue - textColor.blue)), 0.05f)
        }
    }

    @Test
    fun `waiting invitations are counted on the menu button`() {
        show(invites = 3)

        rule.onNodeWithContentDescription("Open drawer, Invites: 3").assertIsDisplayed()
    }

    private fun openDrawer(invites: Int = 0) {
        rule.onNodeWithContentDescription(if (invites > 0) "Open drawer, Invites: $invites" else "Open drawer").performClick()
        rule.waitForIdle()
        assertEquals(DrawerValue.Open, drawer.currentValue)
    }

    private fun pressBack() {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }

    @Test
    fun `waiting invitations are drawn on the menu button's icon and on the avatar`() {
        show(invites = 99)
        assertBadgeOnIcon("Open drawer, Invites: 99")

        openDrawer(invites = 99)
        assertBadgeOnIcon("More menu, 99 invites pending")
    }

    /** The badge's color fills the upper end corner of the button's icon, and the number is no item of its own. */
    private fun assertBadgeOnIcon(description: String) {
        val button = button(description)
        val pixels = rule.onRoot().captureToImage().toPixelMap()
        val filled = (button.top.toInt() until button.center.y.toInt() + 2).sumOf { y ->
            (button.center.x.toInt() until button.right.toInt()).count { x -> pixels[x, y] == badgeColor }
        }
        assertTrue("$description: $filled px of the badge", filled > 60)
        rule.onNodeWithText("99").assertDoesNotExist()
    }

    @Test
    fun `the avatar in the drawer closes it and opens the account hub, and back leads to the calendar`() {
        show(invites = 3)
        val avatar = rule.onNodeWithContentDescription("More menu, 3 invites pending")
        avatar.assertIsNotDisplayed()

        openDrawer(invites = 3)
        avatar.assertIsDisplayed().performClick()
        rule.waitForIdle()

        rule.onNodeWithText("Go to date").assertIsDisplayed()
        assertEquals(DrawerValue.Closed, drawer.currentValue)

        pressBack()

        rule.onNodeWithText("Go to date").assertDoesNotExist()
        assertEquals(DrawerValue.Closed, drawer.currentValue)
        assertFalse(rule.activity.isFinishing)
    }

    @Test
    fun `back closes an open drawer, not the app`() {
        show()
        openDrawer()

        pressBack()

        assertEquals(DrawerValue.Closed, drawer.currentValue)
        assertFalse(rule.activity.isFinishing)
    }

    @Test
    fun `back closes the drawer before a view's own way back`() {
        show(viewMode = ViewMode.YEAR)
        openDrawer()

        pressBack()

        assertEquals(DrawerValue.Closed, drawer.currentValue)
        assertEquals(emptyList<ViewMode>(), shownViews)

        pressBack()

        assertEquals(listOf(ViewMode.MONTH), shownViews)
    }
}
