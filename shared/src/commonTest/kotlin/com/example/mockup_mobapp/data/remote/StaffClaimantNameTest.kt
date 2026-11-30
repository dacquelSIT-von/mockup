package com.example.mockup_mobapp.data.remote

import kotlin.test.Test
import kotlin.test.assertEquals

class StaffClaimantNameTest {
    @Test
    fun claimantIdsAreTrimmedAndDeduplicatedBeforeRpc() {
        assertEquals(
            listOf("student-1", "student-2"),
            distinctClaimantIds(listOf(" student-1 ", "student-2", "student-1", "  "))
        )
    }

    @Test
    fun missingAndBlankProfileNamesAreOmittedFromMapping() {
        val mapped = listOf(
            SupabaseStaffClaimantName("student-1", "  Alex Student "),
            SupabaseStaffClaimantName("student-2", null),
            SupabaseStaffClaimantName("student-3", "   ")
        ).toClaimantNameMap()

        assertEquals(mapOf("student-1" to "Alex Student"), mapped)
    }

    @Test
    fun emptyIdsProduceNoRpcArguments() {
        assertEquals(emptyList(), distinctClaimantIds(emptyList()))
        assertEquals(emptyList(), distinctClaimantIds(listOf("", "  ")))
    }

    @Test
    fun claimantDisplayNeverUsesUuidAsFallback() {
        assertEquals("Name unavailable", claimantDisplayName("student-uuid", emptyMap(), isLoading = false))
        assertEquals("Name unavailable", claimantDisplayName(null, emptyMap(), isLoading = false))
        assertEquals("Name unavailable", claimantDisplayName("student-uuid", mapOf("student-uuid" to " "), isLoading = false))
        assertEquals("Loading name...", claimantDisplayName("student-uuid", emptyMap(), isLoading = true))
        assertEquals("Alex Student", claimantDisplayName("student-uuid", mapOf("student-uuid" to "Alex Student"), isLoading = false))
    }
}
