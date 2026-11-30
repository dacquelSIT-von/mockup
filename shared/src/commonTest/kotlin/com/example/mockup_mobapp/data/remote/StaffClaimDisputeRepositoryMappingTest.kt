package com.example.mockup_mobapp.data.remote

import com.example.mockup_mobapp.data.model.ClaimDisputeStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class StaffClaimDisputeRepositoryMappingTest {
    @Test
    fun staffMappingPreservesDisputeFieldsAndEvidenceWithoutExposingClaimOrReporterIds() {
        val dispute = SupabaseClaimDispute(
            id = "dispute-id",
            claimId = "private-claim-id",
            reporterId = "private-reporter-id",
            explanation = "This claim does not match the item.",
            status = "RESOLVED",
            createdAt = "2026-11-30T10:00:00Z",
            updatedAt = "2026-11-30T11:00:00Z",
            resolvedAt = "2026-11-30T11:00:00Z",
            resolvedBy = "staff-id",
            resolutionNote = "Reviewed the submitted details."
        )
        val evidence = SupabaseClaimDisputeEvidence(
            id = "evidence-id",
            disputeId = "dispute-id",
            objectPath = "reporter/dispute/image.jpg",
            mimeType = "image/jpeg",
            fileSizeBytes = 1024,
            createdAt = "2026-11-30T10:01:00Z"
        )

        val mapped = dispute.toDomain(listOf(evidence))

        assertEquals("dispute-id", mapped.id)
        assertEquals(ClaimDisputeStatus.RESOLVED, mapped.status)
        assertEquals("This claim does not match the item.", mapped.explanation)
        assertEquals("Reviewed the submitted details.", mapped.resolutionNote)
        assertEquals("reporter/dispute/image.jpg", mapped.evidence.single().objectPath)
        // Claim and reporter identifiers are absent from the student-facing domain model.
        assertEquals(false, mapped.toString().contains("private-claim-id"))
        assertEquals(false, mapped.toString().contains("private-reporter-id"))
    }

    @Test
    fun staffResultsExcludeDrafts() {
        val rows = listOf("DRAFT", "OPEN", "RESOLVED", "DISMISSED").mapIndexed { index, status ->
            SupabaseClaimDispute(
                id = "id-$index",
                claimId = "claim-$index",
                reporterId = "reporter-$index",
                explanation = "Explanation text",
                status = status,
                createdAt = "timestamp",
                updatedAt = "timestamp"
            )
        }

        assertEquals(listOf("OPEN", "RESOLVED", "DISMISSED"), rows.submittedStaffDisputes().map { it.status })
    }

    @Test
    fun resolutionNoteValidationAcceptsEmptyAndMaximumLengthNotes() {
        assertNull(validateStaffDisputeResolution("RESOLVED", "  "))
        assertEquals("Dismissed after review", validateStaffDisputeResolution("DISMISSED", " Dismissed after review "))
        assertEquals("x".repeat(2000), validateStaffDisputeResolution("RESOLVED", "x".repeat(2000)))
    }

    @Test
    fun resolutionNoteValidationRejectsInvalidDecisionAndOversizedNote() {
        assertFailsWith<IllegalArgumentException> {
            validateStaffDisputeResolution("APPROVE", null)
        }
        assertFailsWith<IllegalArgumentException> {
            validateStaffDisputeResolution("DISMISSED", "x".repeat(2001))
        }
    }
}
