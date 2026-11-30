package com.example.mockup_mobapp.domain.repository

import com.example.mockup_mobapp.data.model.ClaimDispute
import com.example.mockup_mobapp.data.model.ClaimDisputeEvidence

/**
 * Operations for a student's claim dispute workflow.
 * Implementations propagate authentication, PostgREST, and Storage failures.
 */
interface ClaimDisputeRepository {
    /** Creates or resumes a draft for the item's sole eligible pending claim and returns its dispute ID. */
    suspend fun createOrResumeDraft(itemId: String, explanation: String): String

    /** Reserves and uploads one already-validated image for a draft. */
    suspend fun uploadEvidence(
        disputeId: String,
        mimeType: String,
        bytes: ByteArray
    ): ClaimDisputeEvidence

    /** Finalizes an uploaded draft and returns the reporter-visible dispute. */
    suspend fun finalizeDispute(disputeId: String): ClaimDispute

    /** Returns the authenticated student's disputes with their evidence metadata. */
    suspend fun getMyDisputes(): List<ClaimDispute>

    /** Returns submitted disputes for staff, including their evidence metadata. */
    suspend fun getStaffDisputes(): List<ClaimDispute>

    /** Downloads an evidence image through the authenticated private-bucket API. */
    suspend fun downloadEvidence(objectPath: String): ByteArray

    /** Resolves or dismisses an open dispute, optionally recording a staff note. */
    suspend fun resolveDispute(
        disputeId: String,
        decision: String,
        resolutionNote: String?
    ): ClaimDispute
}

class ClaimDisputeUploadException(
    message: String,
    cause: Throwable,
    val uploadedEvidence: ClaimDisputeEvidence? = null
) : Exception(message, cause)
