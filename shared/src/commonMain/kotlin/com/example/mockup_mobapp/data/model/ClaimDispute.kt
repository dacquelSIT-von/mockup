package com.example.mockup_mobapp.data.model

enum class ClaimDisputeStatus {
    DRAFT,
    OPEN,
    RESOLVED,
    DISMISSED
}

/** Student-facing dispute data. The related claim ID and reporter ID are intentionally omitted. */
data class ClaimDispute(
    val id: String,
    val explanation: String,
    val status: ClaimDisputeStatus,
    val createdAt: String,
    val updatedAt: String,
    val resolvedAt: String?,
    val resolutionNote: String?,
    val evidence: List<ClaimDisputeEvidence> = emptyList()
)

data class ClaimDisputeEvidence(
    val id: String,
    val objectPath: String,
    val mimeType: String,
    val fileSizeBytes: Long,
    val createdAt: String
)
