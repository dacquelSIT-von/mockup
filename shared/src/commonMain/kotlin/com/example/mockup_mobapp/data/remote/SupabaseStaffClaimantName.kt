package com.example.mockup_mobapp.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class SupabaseGetStaffClaimantNamesParams(
    @SerialName("p_claimant_ids")
    val claimantIds: List<String>
)

@Serializable
internal data class SupabaseStaffClaimantName(
    @SerialName("claimant_id")
    val claimantId: String,
    @SerialName("full_name")
    val fullName: String?
)

internal fun distinctClaimantIds(claimantIds: List<String>): List<String> =
    claimantIds.asSequence()
        .map(String::trim)
        .filter(String::isNotEmpty)
        .distinct()
        .toList()

internal fun List<SupabaseStaffClaimantName>.toClaimantNameMap(): Map<String, String> =
    mapNotNull { row ->
        row.fullName?.trim()?.takeIf(String::isNotEmpty)?.let { row.claimantId to it }
    }.toMap()

internal fun claimantDisplayName(
    claimantId: String?,
    namesByClaimantId: Map<String, String>,
    isLoading: Boolean
): String = when {
    isLoading -> "Loading name..."
    claimantId.isNullOrBlank() -> "Name unavailable"
    else -> namesByClaimantId[claimantId]?.trim()?.takeIf(String::isNotEmpty) ?: "Name unavailable"
}
