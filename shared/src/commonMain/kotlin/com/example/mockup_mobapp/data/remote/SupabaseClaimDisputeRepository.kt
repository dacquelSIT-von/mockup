package com.example.mockup_mobapp.data.remote

import com.example.mockup_mobapp.data.model.ClaimDispute
import com.example.mockup_mobapp.data.model.ClaimDisputeEvidence
import com.example.mockup_mobapp.data.model.ClaimDisputeStatus
import com.example.mockup_mobapp.domain.repository.ClaimDisputeUploadException
import com.example.mockup_mobapp.domain.repository.ClaimDisputeRepository
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

private const val EvidenceBucket = "claim-dispute-evidence"
private const val MaxEvidenceBytes = 5 * 1024 * 1024L
private val AllowedEvidenceMimeTypes = setOf("image/jpeg", "image/png", "image/webp")

class SupabaseClaimDisputeRepository : ClaimDisputeRepository {

    override suspend fun createOrResumeDraft(itemId: String, explanation: String): String {
        return try {
            supabase.postgrest.rpc(
                function = "create_claim_dispute_draft_for_item",
                parameters = SupabaseCreateClaimDisputeDraftForItemParams(
                    itemId = itemId,
                    explanation = explanation
                )
            ).decodeAs<String>()
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            logClaimDisputeFailure("create draft RPC", exception)
            throw exception
        }
    }

    override suspend fun uploadEvidence(
        disputeId: String,
        mimeType: String,
        bytes: ByteArray
    ): ClaimDisputeEvidence {
        require(mimeType in AllowedEvidenceMimeTypes) {
            "Evidence must be a JPEG, PNG, or WebP image."
        }
        require(bytes.isNotEmpty() && bytes.size.toLong() <= MaxEvidenceBytes) {
            "Evidence images must be between 1 byte and 5 MB."
        }

        val objectPath = try {
            supabase.postgrest.rpc(
                function = "reserve_claim_dispute_evidence",
                parameters = SupabaseReserveClaimDisputeEvidenceParams(
                    disputeId = disputeId,
                    mimeType = mimeType,
                    fileSizeBytes = bytes.size.toLong()
                )
            ).decodeAs<String>()
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            logClaimDisputeFailure("evidence reservation RPC", exception)
            throw exception
        }
        val reservation = try {
            getEvidenceByObjectPath(objectPath)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            logClaimDisputeFailure("evidence reservation lookup", exception)
            val wasReleased = releaseIfUnused(objectPath)
            throw ClaimDisputeUploadException(
                if (wasReleased) {
                    "Couldn't prepare the evidence upload. Its unused reservation was released."
                } else {
                    "Couldn't confirm the evidence reservation. The draft may need to be retried."
                },
                exception
            )
        }

        try {
            supabase.storage.from(EvidenceBucket).upload(objectPath, bytes) {
                upsert = false
                contentType = ContentType.parse(mimeType)
            }
        } catch (exception: CancellationException) {
            withContext(NonCancellable) {
                releaseIfUnused(objectPath)
            }
            throw exception
        } catch (exception: Exception) {
            logClaimDisputeFailure("Storage evidence upload", exception)
            val objectExists = try {
                supabase.storage.from(EvidenceBucket).exists(objectPath)
            } catch (_: Exception) {
                null
            }
            val wasReleased = if (objectExists == false) {
                releaseReservation(reservation.id)
            } else {
                false
            }
            throw ClaimDisputeUploadException(
                if (wasReleased) {
                    "Evidence upload failed. Its unused reservation was released; please try again."
                } else if (objectExists == true) {
                    "The upload response was interrupted, but the evidence is saved in your draft. Retry to finish submitting."
                } else {
                    "Evidence upload could not be confirmed. Its draft reservation was retained for a safe retry."
                },
                exception,
                uploadedEvidence = reservation.toDomain().takeIf { objectExists == true }
            )
        }

        return reservation.toDomain()
    }

    override suspend fun finalizeDispute(disputeId: String): ClaimDispute {
        try {
            supabase.postgrest.rpc(
                function = "finalize_claim_dispute",
                parameters = SupabaseFinalizeClaimDisputeParams(disputeId)
            )
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            logClaimDisputeFailure("finalize RPC", exception)
            throw exception
        }
        return try {
            getDisputeById(disputeId)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            logClaimDisputeFailure("finalized dispute readback", exception)
            throw exception
        }
    }

    override suspend fun getMyDisputes(): List<ClaimDispute> {
        val disputes = supabase.postgrest.rpc("get_my_claim_disputes")
            .decodeList<SupabaseClaimDispute>()
        if (disputes.isEmpty()) return emptyList()

        // RLS limits this result to evidence for disputes owned by the caller.
        val evidenceByDispute = supabase.from("claim_dispute_evidence")
            .select()
            .decodeList<SupabaseClaimDisputeEvidence>()
            .groupBy { it.disputeId }

        return disputes.map { dispute ->
            dispute.toDomain(evidenceByDispute[dispute.id].orEmpty())
        }
    }

    override suspend fun getStaffDisputes(): List<ClaimDispute> {
        val disputes = try {
            supabase.postgrest.rpc("get_staff_claim_disputes")
                .decodeList<SupabaseClaimDispute>()
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            logClaimDisputeFailure("staff disputes RPC", exception)
            throw exception
        }
        if (disputes.isEmpty()) return emptyList()

        val evidenceByDispute = try {
            supabase.from("claim_dispute_evidence")
                .select()
                .decodeList<SupabaseClaimDisputeEvidence>()
                .groupBy { it.disputeId }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            logClaimDisputeFailure("staff dispute evidence metadata", exception)
            throw exception
        }

        // The RPC excludes drafts. Keep that boundary explicit in the UI model too.
        return disputes
            .submittedStaffDisputes()
            .map { dispute -> dispute.toDomain(evidenceByDispute[dispute.id].orEmpty()) }
    }

    override suspend fun downloadEvidence(objectPath: String): ByteArray {
        require(objectPath.isNotBlank()) { "Evidence path is required." }
        return try {
            supabase.storage.from(EvidenceBucket).downloadAuthenticated(objectPath)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            logClaimDisputeFailure("authenticated evidence download", exception)
            throw exception
        }
    }

    override suspend fun resolveDispute(
        disputeId: String,
        decision: String,
        resolutionNote: String?
    ): ClaimDispute {
        val note = validateStaffDisputeResolution(decision, resolutionNote)
        try {
            supabase.postgrest.rpc(
                function = "resolve_claim_dispute",
                parameters = SupabaseResolveClaimDisputeParams(
                    disputeId = disputeId,
                    decision = decision,
                    resolutionNote = note
                )
            )
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            logClaimDisputeFailure("resolve dispute RPC", exception)
            throw exception
        }
        return getDisputeById(disputeId)
    }

    private suspend fun getDisputeById(disputeId: String): ClaimDispute {
        val dispute = supabase.from("claim_disputes")
            .select {
                filter { eq("id", disputeId) }
            }
            .decodeSingle<SupabaseClaimDispute>()
        val evidence = supabase.from("claim_dispute_evidence")
            .select {
                filter { eq("dispute_id", disputeId) }
            }
            .decodeList<SupabaseClaimDisputeEvidence>()
        return dispute.toDomain(evidence)
    }

    /** Authenticated PostgREST lookup; the draft reporter SELECT policy permits this row. */
    private suspend fun getEvidenceByObjectPath(objectPath: String): SupabaseClaimDisputeEvidence =
        supabase.from("claim_dispute_evidence")
            .select {
                filter { eq("object_path", objectPath) }
            }
            .decodeSingle()

    /** Never release a path if Storage reports it exists or cannot confirm absence. */
    private suspend fun releaseIfUnused(objectPath: String): Boolean = try {
        val evidence = getEvidenceByObjectPath(objectPath)
        val bucket = supabase.storage.from(EvidenceBucket)
        if (bucket.exists(objectPath)) {
            false
        } else {
            releaseReservation(evidence.id)
        }
    } catch (_: Exception) {
        false
    }

    private suspend fun releaseReservation(evidenceId: String): Boolean =
        supabase.postgrest.rpc(
            function = "release_claim_dispute_evidence_reservation",
            parameters = SupabaseReleaseClaimDisputeEvidenceReservationParams(evidenceId)
        ).decodeAs<Boolean>()
}

private fun logClaimDisputeFailure(operation: String, exception: Exception) {
    println("Claim dispute $operation failed.")
    exception.printStackTrace()
}

internal fun List<SupabaseClaimDispute>.submittedStaffDisputes(): List<SupabaseClaimDispute> =
    filter { it.status.uppercase() in setOf("OPEN", "RESOLVED", "DISMISSED") }

internal fun validateStaffDisputeResolution(decision: String, resolutionNote: String?): String? {
    require(decision == "RESOLVED" || decision == "DISMISSED") {
        "Decision must be RESOLVED or DISMISSED."
    }
    val note = resolutionNote?.trim()?.takeIf { it.isNotEmpty() }
    require(note == null || note.length <= 2000) {
        "Resolution note must be 2,000 characters or fewer."
    }
    return note
}

internal fun SupabaseClaimDispute.toDomain(
    evidence: List<SupabaseClaimDisputeEvidence> = emptyList()
): ClaimDispute = ClaimDispute(
    id = id,
    explanation = explanation,
    status = ClaimDisputeStatus.valueOf(status.uppercase()),
    createdAt = createdAt,
    updatedAt = updatedAt,
    resolvedAt = resolvedAt,
    resolutionNote = resolutionNote,
    evidence = evidence.map { it.toDomain() }
)

private fun SupabaseClaimDisputeEvidence.toDomain(): ClaimDisputeEvidence =
    ClaimDisputeEvidence(
        id = id,
        objectPath = objectPath,
        mimeType = mimeType,
        fileSizeBytes = fileSizeBytes,
        createdAt = createdAt
    )
