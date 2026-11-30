package com.example.mockup_mobapp.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.example.mockup_mobapp.data.model.Claim
import com.example.mockup_mobapp.data.model.ClaimStatus
import com.example.mockup_mobapp.data.model.FoundItem
import com.example.mockup_mobapp.data.model.UserRole
import com.example.mockup_mobapp.data.remote.claimantDisplayName
import com.example.mockup_mobapp.domain.repository.ClaimDisputeRepository
import com.example.mockup_mobapp.domain.repository.FoundItemRepository
import com.example.mockup_mobapp.ui.components.AppCard
import com.example.mockup_mobapp.ui.components.StatusBadge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.decodeToImageBitmap

@Composable
fun StaffClaimScreen(
    repository: FoundItemRepository,
    disputeRepository: ClaimDisputeRepository,
    userRole: UserRole
) {
    if (userRole != UserRole.STAFF) {
        AppCard(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
            Text("Staff access is required to review claims and disputes.", modifier = Modifier.padding(20.dp))
        }
        return
    }
    val coroutineScope = rememberCoroutineScope()
    var claims by remember { mutableStateOf<List<Claim>>(emptyList()) }
    var items by remember { mutableStateOf<List<FoundItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var submittingClaimId by remember { mutableStateOf<String?>(null) }
    var decisionMessage by remember { mutableStateOf<String?>(null) }
    var decisionFailed by remember { mutableStateOf(false) }
    var decisionRefreshFailed by remember { mutableStateOf(false) }
    var claimantNames by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var claimantNamesLoading by remember { mutableStateOf(true) }
    var claimantNamesFailed by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableStateOf(StaffReviewTab.CLAIMS) }
    var disputes by remember { mutableStateOf<List<com.example.mockup_mobapp.data.model.ClaimDispute>>(emptyList()) }
    var disputesLoading by remember { mutableStateOf(true) }
    var disputesError by remember { mutableStateOf<String?>(null) }
    var disputesRefreshKey by remember { mutableIntStateOf(0) }
    var resolvingDisputeId by remember { mutableStateOf<String?>(null) }
    var resolutionMessage by remember { mutableStateOf<String?>(null) }
    var resolutionFailed by remember { mutableStateOf(false) }
    var resolutionNotes by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var evidenceImages by remember { mutableStateOf<Map<String, ImageBitmap>>(emptyMap()) }
    var downloadingEvidencePath by remember { mutableStateOf<String?>(null) }
    var evidenceError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(repository, refreshKey) {
        isLoading = true
        errorMessage = null
        try {
            val loadedClaims = repository.getClaims()
            val loadedItems = repository.getFoundItems()
            claims = loadedClaims
            items = loadedItems
            decisionRefreshFailed = false
            claimantNames = emptyMap()
            claimantNamesFailed = false
            isLoading = false
            claimantNamesLoading = true
            try {
                claimantNames = repository.getStaffClaimantNames(
                    loadedClaims.mapNotNull { it.claimantId }
                )
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                // Name lookup is supplementary; claim review remains available.
                claimantNamesFailed = true
            } finally {
                claimantNamesLoading = false
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            errorMessage = "Unable to load claims. Check your connection and try again."
        } finally {
            isLoading = false
            claimantNamesLoading = false
        }
    }

    LaunchedEffect(disputeRepository, disputesRefreshKey) {
        disputesLoading = true
        disputesError = null
        try {
            disputes = disputeRepository.getStaffDisputes()
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            disputesError = "Unable to load submitted disputes. Check your connection and try again."
        } finally {
            disputesLoading = false
        }
    }

    fun submitDecision(claim: Claim, decision: String) {
        if (submittingClaimId != null) return
        coroutineScope.launch {
            submittingClaimId = claim.id
            decisionMessage = null
            try {
                repository.reviewClaim(claimId = claim.id, decision = decision)
                decisionMessage = if (decision == "APPROVE") {
                    "Claim approved."
                } else {
                    "Claim rejected."
                }
                decisionFailed = false
                decisionRefreshFailed = false
                try {
                    claims = repository.getClaims()
                } catch (exception: CancellationException) {
                    throw exception
                } catch (_: Exception) {
                    decisionMessage = "Decision saved, but the claims list could not refresh. Retry to reload it."
                    decisionFailed = true
                    decisionRefreshFailed = true
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                decisionMessage = "Unable to update this claim. Please try again."
                decisionFailed = true
            } finally {
                submittingClaimId = null
            }
        }
    }

    fun resolveDispute(disputeId: String, decision: String) {
        if (resolvingDisputeId != null) return
        val note = resolutionNotes[disputeId].orEmpty().trim()
        if (note.length > 2000) {
            resolutionMessage = "Resolution notes must be 2,000 characters or fewer."
            resolutionFailed = true
            return
        }
        coroutineScope.launch {
            resolvingDisputeId = disputeId
            resolutionMessage = null
            try {
                disputeRepository.resolveDispute(disputeId, decision, note.takeIf { it.isNotEmpty() })
                resolutionMessage = if (decision == "RESOLVED") "Dispute resolved." else "Dispute dismissed."
                resolutionFailed = false
                disputesRefreshKey++
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                resolutionMessage = "Unable to update this dispute. Please try again."
                resolutionFailed = true
            } finally {
                resolvingDisputeId = null
            }
        }
    }

    val pendingClaims = claims.filter { it.status == ClaimStatus.PENDING }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 900.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Staff Reviews", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Review ownership claims and submitted concerns.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedTab == StaffReviewTab.CLAIMS,
                    onClick = { selectedTab = StaffReviewTab.CLAIMS },
                    label = { Text("Claims to Review") }
                )
                FilterChip(
                    selected = selectedTab == StaffReviewTab.DISPUTES,
                    onClick = { selectedTab = StaffReviewTab.DISPUTES },
                    label = { Text("Claim Disputes") }
                )
            }

            if (selectedTab == StaffReviewTab.CLAIMS) {
            if (claimantNamesFailed) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Claimant names couldn't be loaded. Claim review is still available.",
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { refreshKey++ }) { Text("Retry") }
                }
            }
            decisionMessage?.let { message ->
                Column {
                    Text(
                        message,
                        color = if (decisionFailed) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (decisionRefreshFailed) {
                        TextButton(onClick = { refreshKey++ }) { Text("Refresh claims") }
                    }
                }
            }

            when {
                isLoading -> AppCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator()
                        Spacer(Modifier.width(12.dp))
                        Text("Loading claims…")
                    }
                }

                errorMessage != null -> AppCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Claims are unavailable", style = MaterialTheme.typography.titleMedium)
                        Text(
                            errorMessage!!,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = { refreshKey++ }) { Text("Try again") }
                    }
                }

                pendingClaims.isEmpty() -> AppCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("No pending claims", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "New ownership claims will appear here for review.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                else -> {
                    Text(
                        "Pending claims · ${pendingClaims.size}",
                        style = MaterialTheme.typography.titleLarge
                    )
                    pendingClaims.forEach { claim ->
                        val item = items.find { it.id == claim.itemId }
                        val isThisClaimSubmitting = submittingClaimId == claim.id
                        AppCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            item?.itemName ?: "Unknown item",
                                            style = MaterialTheme.typography.titleLarge
                                        )
                                        item?.let {
                                            Text(
                                                "${it.category} · ${it.location} · ${it.dateFound}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    StatusBadge(claim.status.name)
                                }

                                HorizontalDivider()
                                ClaimDetail(
                                    "Claimant",
                                    claimantDisplayName(
                                        claim.claimantId,
                                        claimantNames,
                                        claimantNamesLoading
                                    )
                                )
                                ClaimDetail("Claim reason", claim.claimReason.ifBlank { "No reason provided." })
                                ClaimDetail(
                                    "Identifying details",
                                    claim.identifyingDetails.ifBlank { "No identifying details provided." }
                                )
                                ClaimDetail("Submitted", claim.createdAt)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Button(
                                        onClick = { submitDecision(claim, "APPROVE") },
                                        enabled = submittingClaimId == null,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        if (isThisClaimSubmitting) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp
                                            )
                                            Spacer(Modifier.width(8.dp))
                                        }
                                        Text(if (isThisClaimSubmitting) "Updating…" else "Approve")
                                    }
                                    OutlinedButton(
                                        onClick = { submitDecision(claim, "REJECT") },
                                        enabled = submittingClaimId == null,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Reject")
                                    }
                                }
                            }
                        }
                    }
                }
            }
            } else {
                resolutionMessage?.let {
                    Text(it, color = if (resolutionFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                }
                evidenceError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                when {
                    disputesLoading -> AppCard(modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator()
                            Spacer(Modifier.width(12.dp))
                            Text("Loading submitted disputes...")
                        }
                    }
                    disputesError != null -> AppCard(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Disputes are unavailable", style = MaterialTheme.typography.titleMedium)
                            Text(disputesError!!, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Button(onClick = { disputesRefreshKey++ }) { Text("Try again") }
                        }
                    }
                    disputes.isEmpty() -> AppCard(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("No submitted disputes", style = MaterialTheme.typography.titleLarge)
                            Text("Student concerns about pending claims will appear here.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    else -> disputes.forEach { dispute ->
                        val isOpen = dispute.status == com.example.mockup_mobapp.data.model.ClaimDisputeStatus.OPEN
                        AppCard(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text("Claim dispute", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                                    StatusBadge(dispute.status.name)
                                }
                                ClaimDetail("Submitted", dispute.createdAt)
                                ClaimDetail("Student explanation", dispute.explanation)
                                Text("Evidence · ${dispute.evidence.size} image${if (dispute.evidence.size == 1) "" else "s"}", style = MaterialTheme.typography.labelLarge)
                                dispute.evidence.forEach { evidence ->
                                    val image = evidenceImages[evidence.objectPath]
                                    if (image == null) {
                                        OutlinedButton(
                                            onClick = {
                                                if (downloadingEvidencePath == null) coroutineScope.launch {
                                                    downloadingEvidencePath = evidence.objectPath
                                                    evidenceError = null
                                                    try {
                                                        val bytes = disputeRepository.downloadEvidence(evidence.objectPath)
                                                        evidenceImages = evidenceImages + (evidence.objectPath to bytes.decodeToImageBitmap())
                                                    } catch (exception: CancellationException) {
                                                        throw exception
                                                    } catch (_: Exception) {
                                                        evidenceError = "Unable to load an evidence image. Please retry."
                                                    } finally {
                                                        downloadingEvidencePath = null
                                                    }
                                                }
                                            },
                                            enabled = downloadingEvidencePath == null
                                        ) {
                                            if (downloadingEvidencePath == evidence.objectPath) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                            Spacer(Modifier.width(8.dp))
                                            Text("View evidence image")
                                        }
                                    } else {
                                        Image(
                                            bitmap = image,
                                            contentDescription = "Dispute evidence image",
                                            modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp).clip(RoundedCornerShape(12.dp)),
                                            contentScale = ContentScale.Fit
                                        )
                                    }
                                }
                                if (dispute.resolutionNote?.isNotBlank() == true) {
                                    ClaimDetail("Staff resolution note", dispute.resolutionNote)
                                }
                                if (isOpen) {
                                    OutlinedTextField(
                                        value = resolutionNotes[dispute.id].orEmpty(),
                                        onValueChange = { value -> resolutionNotes = resolutionNotes + (dispute.id to value.take(2001)) },
                                        modifier = Modifier.fillMaxWidth(),
                                        label = { Text("Resolution note (optional)") },
                                        supportingText = { Text("${resolutionNotes[dispute.id].orEmpty().length}/2000") },
                                        isError = resolutionNotes[dispute.id].orEmpty().length > 2000,
                                        enabled = resolvingDisputeId == null
                                    )
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Button(onClick = { resolveDispute(dispute.id, "RESOLVED") }, enabled = resolvingDisputeId == null && resolutionNotes[dispute.id].orEmpty().length <= 2000, modifier = Modifier.weight(1f)) {
                                            if (resolvingDisputeId == dispute.id) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                            Spacer(Modifier.width(8.dp)); Text("Resolve")
                                        }
                                        OutlinedButton(onClick = { resolveDispute(dispute.id, "DISMISSED") }, enabled = resolvingDisputeId == null && resolutionNotes[dispute.id].orEmpty().length <= 2000, modifier = Modifier.weight(1f)) { Text("Dismiss") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private enum class StaffReviewTab { CLAIMS, DISPUTES }

@Composable
private fun ClaimDetail(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
