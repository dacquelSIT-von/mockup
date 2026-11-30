package com.example.mockup_mobapp.ui.screens

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FoundDateValidationTest {
    private val today = LocalDate(2026, 11, 30)

    @Test
    fun acceptsValidPastDate() {
        assertNull(foundDateValidationError("2026/11/29", today))
    }

    @Test
    fun acceptsToday() {
        assertNull(foundDateValidationError("2026/11/30", today))
    }

    @Test
    fun rejectsFutureDate() {
        assertEquals(
            "Date Found cannot be in the future.",
            foundDateValidationError("2026/12/01", today)
        )
    }

    @Test
    fun rejectsInvalidCalendarDate() {
        assertEquals(
            "Enter a valid calendar date.",
            foundDateValidationError("2026/02/30", today)
        )
    }

    @Test
    fun rejectsEmptyDate() {
        assertEquals(
            "Date Found is required.",
            foundDateValidationError("", today)
        )
    }
}
