package org.onekash.kashcal.ui.components.pickers

import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Tests the date and time sheet grid's look helpers: [sheetDayLook] and [bandSpan].
 */
class DateTimeSheetGridLookTest {

    // ---- sheetDayLook: selected > other range end > today > in range > plain ----

    @Test
    fun `the selected day wins over every other look`() {
        assertEquals(SheetDayLook.SELECTED, sheetDayLook(isSelected = true, isToday = true, part = RangePart.END))
        assertEquals(SheetDayLook.SELECTED, sheetDayLook(isSelected = true, isToday = false, part = RangePart.NONE))
    }

    @Test
    fun `the range end not being edited wins over today`() {
        assertEquals(SheetDayLook.RANGE_END, sheetDayLook(isSelected = false, isToday = true, part = RangePart.START))
        assertEquals(SheetDayLook.RANGE_END, sheetDayLook(isSelected = false, isToday = false, part = RangePart.END))
    }

    @Test
    fun `today wins over a day inside the range`() {
        assertEquals(SheetDayLook.TODAY, sheetDayLook(isSelected = false, isToday = true, part = RangePart.MIDDLE))
        assertEquals(SheetDayLook.TODAY, sheetDayLook(isSelected = false, isToday = true, part = RangePart.NONE))
    }

    @Test
    fun `days inside the range and plain days`() {
        assertEquals(SheetDayLook.IN_RANGE, sheetDayLook(isSelected = false, isToday = false, part = RangePart.MIDDLE))
        assertEquals(SheetDayLook.PLAIN, sheetDayLook(isSelected = false, isToday = false, part = RangePart.NONE))
    }

    // ---- bandSpan: each end carries the band on its half toward the rest of the range ----

    @Test
    fun `the band covers the inner halves of the ends left to right`() {
        assertEquals(0.5f to 0.5f, bandSpan(RangePart.START, LayoutDirection.Ltr))
        assertEquals(0f to 0.5f, bandSpan(RangePart.END, LayoutDirection.Ltr))
        assertEquals(0f to 1f, bandSpan(RangePart.MIDDLE, LayoutDirection.Ltr))
    }

    @Test
    fun `the band mirrors right to left`() {
        assertEquals(0f to 0.5f, bandSpan(RangePart.START, LayoutDirection.Rtl))
        assertEquals(0.5f to 0.5f, bandSpan(RangePart.END, LayoutDirection.Rtl))
        assertEquals(0f to 1f, bandSpan(RangePart.MIDDLE, LayoutDirection.Rtl))
    }

    @Test
    fun `no band outside a range`() {
        assertNull(bandSpan(RangePart.NONE, LayoutDirection.Ltr))
    }
}
