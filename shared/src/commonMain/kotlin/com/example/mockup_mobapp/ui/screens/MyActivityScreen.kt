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
import com.example.mockup_mobapp.data.model.ClaimDispute
import com.example.mockup_mobapp.data.model.FoundItem
import com.example.mockup_mobapp.data.model.UserRole
import com.example.mockup_mobapp.domain.repository.ClaimDisputeRepository
import com.example.mockup_mobapp.domain.repository.FoundItemRepository
import com.example.mockup_mobapp.ui.components.AppCard
import com.example.mockup_mobapp.ui.components.StatusBadge
import kotlinx.coroutines.CancellationException

@Composable
fun MyActivityScreen(
    repository: FoundItemRepository,
    claimDisputeRepository: ClaimDisputeRepository,
    currentUserId: String,
    userRole: UserRole
) {
    var selectedTab by remember(userRole) { mutableIntStateOf(0) }
    var reports by remember { mutableStateOf<List<FoundItem>>(emptyList()) }
    var claims by remember { mutableStateOf<List<Claim>>(emptyList()) }
    var disputes by remember { mutableStateOf<List<ClaimDispute>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var disputesLoading by remember(userRole) { mutableStateOf(userRole == UserRole.STUDENT) }
    var disputesError by remember { mutableStateOf<String?>(null) }
    var disputesRefreshKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(repository, currentUserId, userRole, refreshKey) {
        isLoading = true
        errorMessage = null
        try {
            val loadedReports = repository.getFoundItems()
            val loadedClaims = if (userRole == UserRole.STAFF) {
                emptyList()
            } else {
                repository.getClaims()
            }
            reports = loadedReports
            claims = loadedClaims
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            errorMessage = if (userRole == UserRole.STAFF) {
                "Unable to load reports. Check your connection and try again."
            } else {
                "Unable to load your activity. Check your connection and try again."
            }
        } finally {
            isLoading = false
        }
    }

    LaunchedEffect(claimDisputeRepository, currentUserId, userRole, disputesRefreshKey) {
        if (userRole != UserRole.STUDENT) {
            disputes = emptyList()
            disputesLoading = false
            disputesError = null
            return@LaunchedEffect
        }

        disputes = emptyList()
        disputesLoading = true
        disputesError = null
        try {
            disputes = claimDisputeRepository.getMyDisputes()
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            disputesError = "Unable to load your disputes. Check your connection and try again."
        } finally {
            disputesLoading = false
        }
    }

    val visibleReports = if (userRole == UserRole.STAFF) {
        reports
    } else {
        reports.filter { it.userId == currentUserId }
    }
    val visibleClaims = claims.filter { it.claimantId == currentUserId }
    val tabCount = if (userRole == UserRole.STUDENT) 3 else 2
    val activeTab = selectedTab.coerceIn(0, tabCount - 1)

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
            Text(
                if (userRole == UserRole.STAFF) "Reports" else "My Activity",
                style = MaterialTheme.typography.headlineMedium
            )
            Text(
                text = if (userRole == UserRole.STAFF) {
                    "Review item reports submitted by students."
                } else {
                    "Keep track of items you reported and claims you submitted."
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (userRole != UserRole.STAFF) {
                val tabLabels = if (userRole == UserRole.STUDENT) {
                    listOf("My Reports", "My Claims", "My Disputes")
                } else {
                    listOf("My Reports", "My Claims")
                }
                PrimaryTabRow(selectedTabIndex = activeTab) {
                    tabLabels.forEachIndexed { index, label ->
                        Tab(
                            selected = activeTab == index,
                            onClick = { selectedTab = index },
                            text = { Text(label, style = MaterialTheme.typography.labelLarge) }
                        )
                    }
                }
            } else {
                Text("All reports", style = MaterialTheme.typography.titleLarge)
            }

            when {
                isLoading && (userRole != UserRole.STUDENT || activeTab != 2) -> AppCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator()
                        Spacer(Modifier.width(12.dp))
                        Text(if (userRole == UserRole.STAFF) "Loading reports…" else "Loading your activity…")
                    }
                }

                errorMessage != null && (userRole != UserRole.STUDENT || activeTab != 2) -> AppCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Activity is unavailable", style = MaterialTheme.typography.titleMedium)
                        Text(
                            errorMessage!!,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = { refreshKey++ }) { Text("Try again") }
                    }
                }

                userRole == UserRole.STAFF || activeTab == 0 -> {
                    if (visibleReports.isEmpty()) {
                        EmptyActivityState(
                            title = if (userRole == UserRole.STAFF) "No reports yet" else "No reports yet",
                            message = if (userRole == UserRole.STAFF) {
                                "Reports submitted by students will appear here."
                            } else {
                                "Items you report will appear here."
                            }
                        )
                    } else {
                        visibleReports.forEach { item -> ReportActivityCard(item) }
                    }
                }

                activeTab == 1 && visibleClaims.isEmpty() -> EmptyActivityState(
                    title = "No claims yet",
                    message = "Claims you submit for found items will appear here."
                )

                activeTab == 1 -> {
                    visibleClaims.forEach { claim ->
                        ClaimActivityCard(
                            claim = claim,
                            item = reports.find { it.id == claim.itemId }
                        )
                    }
                }

                disputesLoading -> AppCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator()
                        Spacer(Modifier.width(12.dp))
                        Text("Loading your disputes...")
                    }
                }

                disputesError != null -> AppCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Disputes are unavailable", style = MaterialTheme.typography.titleMedium)
                        Text(disputesError!!, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Button(onClick = { disputesRefreshKey++ }) { Text("Try again") }
                    }
                }

                disputes.isEmpty() -> EmptyActivityState(
                    title = "No disputes yet",
                    message = "Disputes you submit about pending claims will appear here."
                )

                else -> disputes.forEach { dispute -> ClaimDisputeActivityCard(dispute) }
            }
        }
    }
}

@Composable
private fun ReportActivityCard(item: FoundItem) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    item.itemName,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                StatusBadge(item.status.name)
            }
            Text(item.category, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text(
                "${item.location} · ${item.dateFound}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (item.description.isNotBlank()) {
                Text(item.description, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun ClaimActivityCard(claim: Claim, item: FoundItem?) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(item?.itemName ?: "Item details unavailable", style = MaterialTheme.typography.titleLarge)
                    item?.let {
                        Text(
                            "${it.category} · ${it.location}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                StatusBadge(claim.status.name)
            }
            ActivityDetail("Your reason", claim.claimReason.ifBlank { "No reason provided." })
            ActivityDetail(
                "Identifying details",
                claim.identifyingDetails.ifBlank { "No identifying details provided." }
            )
            ActivityDetail("Submitted", claim.createdAt)
        }
    }
}

@Composable
private fun ClaimDisputeActivityCard(dispute: ClaimDispute) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Claim dispute", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                StatusBadge(dispute.status.name)
            }
            ActivityDetail("Your explanation", dispute.explanation)
            ActivityDetail("Submitted", dispute.createdAt)
            Text(
                if (dispute.evidence.isEmpty()) "No evidence images attached."
                else "${dispute.evidence.size} evidence image${if (dispute.evidence.size == 1) "" else "s"} attached.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            dispute.resolutionNote?.takeIf { it.isNotBlank() }?.let {
                ActivityDetail("Staff update", it)
            }
        }
    }
}

@Composable
private fun ActivityDetail(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun EmptyActivityState(title: String, message: String) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
