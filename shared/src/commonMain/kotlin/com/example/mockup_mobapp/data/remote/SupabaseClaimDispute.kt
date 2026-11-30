package com.example.mockup_mobapp.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class SupabaseCreateClaimDisputeDraftForItemParams(
    @SerialName("p_item_id")
    val itemId: String,
    @SerialName("p_explanation")
    val explanation: String
)

@Serializable
internal data class SupabaseReserveClaimDisputeEvidenceParams(
    @SerialName("p_dispute_id")
    val disputeId: String,
    @SerialName("p_mime_type")
    val mimeType: String,
    @SerialName("p_file_size_bytes")
    val fileSizeBytes: Long
)

@Serializable
internal data class SupabaseReleaseClaimDisputeEvidenceReservationParams(
    @SerialName("p_evidence_id")
    val evidenceId: String
)

@Serializable
internal data class SupabaseFinalizeClaimDisputeParams(
    @SerialName("p_dispute_id")
    val disputeId: String
)

@Serializable
internal data class SupabaseResolveClaimDisputeParams(
    @SerialName("p_dispute_id")
    val disputeId: String,
    @SerialName("p_decision")
    val decision: String,
    @SerialName("p_resolution_note")
    val resolutionNote: String?
)

/** Complete database row shape. Claim/reporter identifiers stay in the remote layer. */
@Serializable
internal data class SupabaseClaimDispute(
    val id: String,
    @SerialName("claim_id")
    val claimId: String,
    @SerialName("reporter_id")
    val reporterId: String,
    val explanation: String,
    val status: String,
    @SerialName("created_at")
    val createdAt: String,
    @SerialName("updated_at")
    val updatedAt: String,
    @SerialName("resolved_at")
    val resolvedAt: String? = null,
    @SerialName("resolved_by")
    val resolvedBy: String? = null,
    @SerialName("resolution_note")
    val resolutionNote: String? = null
)

@Serializable
internal data class SupabaseClaimDisputeEvidence(
    val id: String,
    @SerialName("dispute_id")
    val disputeId: String,
    @SerialName("object_path")
    val objectPath: String,
    @SerialName("mime_type")
    val mimeType: String,
    @SerialName("file_size_bytes")
    val fileSizeBytes: Long,
    @SerialName("created_at")
    val createdAt: String
)
