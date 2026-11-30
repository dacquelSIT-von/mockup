package com.example.mockup_mobapp.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.mockup_mobapp.data.model.FoundItem
import com.example.mockup_mobapp.domain.repository.FoundItemRepository
import com.example.mockup_mobapp.ui.components.AppCard
import com.example.mockup_mobapp.ui.components.StatusBadge
import kotlinx.coroutines.CancellationException

@Composable
fun HomeScreen(
    repository: FoundItemRepository,
    onFindItem: () -> Unit = {},
    onReportItem: () -> Unit = {},
    onProfile: () -> Unit = {},
    showReportAction: Boolean = true,
    onItemSelected: (FoundItem) -> Unit = {},
    refreshSignal: Int = 0
) {
    var recentItems by remember { mutableStateOf<List<FoundItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var refreshKey by remember { mutableStateOf(0) }

    LaunchedEffect(repository, refreshKey, refreshSignal) {
        isLoading = true
        errorMessage = null
        try {
            recentItems = repository.getFoundItems().take(3)
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            errorMessage = "Unable to load recent reports. Check your connection and try again."
        } finally {
            isLoading = false
        }
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Lost & Found",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "SIT Department",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "Find a lost item or help return something you found.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "How can we help?",
                    style = MaterialTheme.typography.titleLarge
                )
                OutlinedButton(onClick = onFindItem, modifier = Modifier.fillMaxWidth()) {
                    Text("Find an Item")
                }
                if (showReportAction) {
                    androidx.compose.material3.Button(
                        onClick = onReportItem,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Report a Found Item")
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Recent items",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onFindItem) {
                        Text("Browse all")
                    }
                    TextButton(onClick = { refreshKey++ }) {
                        Text("Refresh")
                    }
                }

                when {
                    isLoading -> AppCard(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator()
                                Spacer(Modifier.width(12.dp))
                                Text("Loading recent items…")
                            }
                        }
                    }

                    errorMessage != null -> AppCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Recent items are unavailable", style = MaterialTheme.typography.titleMedium)
                            Text(
                                errorMessage!!,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(onClick = { refreshKey++ }) { Text("Try again") }
                        }
                    }

                    recentItems.isEmpty() -> AppCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("No recent reports", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Newly reported items will appear here.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(onClick = onFindItem) { Text("Browse items") }
                        }
                    }

                    else -> recentItems.forEach { item ->
                        AppCard(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { onItemSelected(item) }
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = item.itemName,
                                        style = MaterialTheme.typography.titleMedium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    StatusBadge(item.status.name)
                                }
                                Text(
                                    text = item.category,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "${item.location} · ${item.dateFound}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "View details →",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
