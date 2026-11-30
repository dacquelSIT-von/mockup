package com.example.mockup_mobapp.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.mockup_mobapp.data.model.Claim
import com.example.mockup_mobapp.data.model.FoundItem
import com.example.mockup_mobapp.data.model.ItemStatus
import com.example.mockup_mobapp.domain.repository.FoundItemRepository
import com.example.mockup_mobapp.ui.components.AppCard
import com.example.mockup_mobapp.ui.components.StatusBadge
import kotlinx.coroutines.launch

@Composable
fun ItemDetailsScreen(
    item: FoundItem,
    repository: FoundItemRepository,
    onReportProblem: () -> Unit = {},
    canReportClaimConcern: Boolean = false,
    onReportClaimConcern: () -> Unit = {}
) {
    val coroutineScope = rememberCoroutineScope()
    var isSubmitting by remember { mutableStateOf(false) }
    var hasSubmittedClaim by remember(item.id) { mutableStateOf(false) }
    var showClaimForm by remember { mutableStateOf(false) }
    var claimReason by remember { mutableStateOf("") }
    var identifyingDetails by remember { mutableStateOf("") }
    var claimMessage by remember { mutableStateOf("") }
    var claimMessageIsError by remember { mutableStateOf(false) }

    val displayedStatus = if (item.status == ItemStatus.AVAILABLE && hasSubmittedClaim) {
        ItemStatus.CLAIM_PENDING
    } else {
        item.status
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 820.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Item Details", style = MaterialTheme.typography.headlineMedium)

            AppCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            item.itemName,
                            style = MaterialTheme.typography.headlineSmall,
                            modifier = Modifier.weight(1f)
                        )
                        StatusBadge(displayedStatus.name)
                    }
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            item.category,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            AppCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text("Item information", style = MaterialTheme.typography.titleLarge)
                    DetailRow("Found at", item.location)
                    HorizontalDivider()
                    DetailRow("Date found", item.dateFound)
                    HorizontalDivider()
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Description", style = MaterialTheme.typography.titleSmall)
                        Text(
                            item.description.ifBlank { "No description was provided for this item." },
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (item.description.isBlank()) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }
            }

            when (displayedStatus) {
                ItemStatus.AVAILABLE -> AppCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Is this your item?", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Submit a claim if you believe this item belongs to you. " +
                                "You may be asked to provide identifying details to verify ownership.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (!showClaimForm) {
                            Button(
                                onClick = {
                                    showClaimForm = true
                                    claimMessage = ""
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("I think this is mine")
                            }
                        } else {
                            OutlinedTextField(
                                value = claimReason,
                                onValueChange = { claimReason = it },
                                label = { Text("Why are you claiming this item?") },
                                placeholder = { Text("Explain why you believe it is yours.") },
                                modifier = Modifier.fillMaxWidth(),
                                minLines = 3
                            )
                            OutlinedTextField(
                                value = identifyingDetails,
                                onValueChange = { identifyingDetails = it },
                                label = { Text("Identifying details") },
                                placeholder = { Text("Share details only the owner would know.") },
                                modifier = Modifier.fillMaxWidth(),
                                minLines = 3
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        showClaimForm = false
                                        claimMessage = ""
                                    },
                                    enabled = !isSubmitting,
                                    modifier = Modifier.weight(1f)
                                ) { Text("Cancel") }
                                Button(
                                    onClick = {
                                        if (
                                            claimReason.isNotBlank() &&
                                            identifyingDetails.isNotBlank() &&
                                            !isSubmitting
                                        ) {
                                            coroutineScope.launch {
                                                isSubmitting = true
                                                claimMessage = ""
                                                try {
                                                    val newClaim = Claim(
                                                        id = "claim-${kotlin.random.Random.nextLong()}",
                                                        itemId = item.id,
                                                        claimantId = null,
                                                        claimReason = claimReason,
                                                        identifyingDetails = identifyingDetails,
                                                        createdAt = kotlin.time.Clock.System.now().toString()
                                                    )
                                                    repository.addClaim(newClaim)
                                                    hasSubmittedClaim = true
                                                    claimMessage = "Your claim has been submitted successfully."
                                                    claimMessageIsError = false
                                                    showClaimForm = false
                                                    claimReason = ""
                                                    identifyingDetails = ""
                                                } catch (_: Exception) {
                                                    claimMessage = "Unable to submit your claim. Please try again."
                                                    claimMessageIsError = true
                                                } finally {
                                                    isSubmitting = false
                                                }
                                            }
                                        } else if (!isSubmitting) {
                                            claimMessage = "Complete both fields before submitting your claim."
                                            claimMessageIsError = true
                                        }
                                    },
                                    enabled = !isSubmitting,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (isSubmitting) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    Text(if (isSubmitting) "Submitting…" else "Submit claim")
                                }
                            }
                        }
                    }
                }

                ItemStatus.CLAIM_PENDING -> AppCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Claim under review", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "A claim has been submitted for this item and is awaiting verification.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (canReportClaimConcern) {
                            OutlinedButton(
                                onClick = onReportClaimConcern,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Report a concern about this claim")
                            }
                        }
                    }
                }

                ItemStatus.RETURNED -> AppCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Item returned", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "This item has already been returned to its owner.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (claimMessage.isNotEmpty()) {
                Text(
                    claimMessage,
                    color = if (claimMessageIsError) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            OutlinedButton(
                onClick = onReportProblem,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Report a problem")
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}
