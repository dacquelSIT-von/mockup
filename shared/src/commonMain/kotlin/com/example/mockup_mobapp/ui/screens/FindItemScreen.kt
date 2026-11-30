package com.example.mockup_mobapp.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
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
import com.example.mockup_mobapp.data.model.ItemStatus
import com.example.mockup_mobapp.domain.repository.FoundItemRepository
import com.example.mockup_mobapp.ui.components.AppCard
import com.example.mockup_mobapp.ui.components.StatusBadge
import kotlinx.coroutines.CancellationException

@Composable
fun FindItemScreen(
    repository: FoundItemRepository,
    onBack: () -> Unit = {},
    onItemSelected: (FoundItem) -> Unit = {},
) {
    var items by remember { mutableStateOf<List<FoundItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var refreshKey by remember { mutableStateOf(0) }

    LaunchedEffect(repository, refreshKey) {
        isLoading = true
        errorMessage = null
        try {
            items = repository.getFoundItems()
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            errorMessage = "Unable to load items. Please check your connection and try again."
        } finally {
            isLoading = false
        }
    }

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All Categories") }
    var selectedLocation by remember { mutableStateOf("All Locations") }
    var selectedTab by remember { mutableStateOf(0) }

    val categories = listOf(
        "All Categories", "Electronics", "Bags", "IDs", "Clothing", "Accessories", "Other"
    )
    val locations = listOf(
        "All Locations", "Library", "Computer Laboratory", "Cafeteria", "Main Building"
    )

    val filteredItems = items.filter { item ->
        val matchesSearch = item.itemName.contains(searchQuery, ignoreCase = true) ||
            item.description.contains(searchQuery, ignoreCase = true)
        val matchesCategory = selectedCategory == "All Categories" || item.category == selectedCategory
        val matchesLocation = selectedLocation == "All Locations" || item.location == selectedLocation
        val selectedStatus = when (selectedTab) {
            0 -> ItemStatus.AVAILABLE
            1 -> ItemStatus.CLAIM_PENDING
            else -> ItemStatus.RETURNED
        }
        item.status == selectedStatus && matchesSearch && matchesCategory && matchesLocation
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val wideLayout = maxWidth >= 600.dp
        Column(
            modifier = Modifier
                .widthIn(max = 900.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            TextButton(onClick = onBack) { Text("← Back to Home") }
            Spacer(Modifier.height(8.dp))
            Text("Find an Item", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                "Search the latest items reported to the SIT Department.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(20.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search items") },
                placeholder = { Text("Name or description") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(Modifier.height(16.dp))
            Text("Filter items", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))

            if (wideLayout) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FilterDropdown(
                        label = "Category",
                        options = categories,
                        selectedOption = selectedCategory,
                        onOptionSelected = { selectedCategory = it },
                        modifier = Modifier.weight(1f)
                    )
                    FilterDropdown(
                        label = "Location",
                        options = locations,
                        selectedOption = selectedLocation,
                        onOptionSelected = { selectedLocation = it },
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterDropdown(
                        "Category", categories, selectedCategory,
                        onOptionSelected = { selectedCategory = it }
                    )
                    FilterDropdown(
                        "Location", locations, selectedLocation,
                        onOptionSelected = { selectedLocation = it }
                    )
                }
            }

            TextButton(
                onClick = {
                    searchQuery = ""
                    selectedCategory = "All Categories"
                    selectedLocation = "All Locations"
                }
            ) { Text("Reset filters") }

            PrimaryScrollableTabRow(selectedTabIndex = selectedTab) {
                listOf("Available", "Claim Pending", "Returned").forEachIndexed { index, label ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text(label, style = MaterialTheme.typography.labelLarge) }
                    )
                }
            }
            Spacer(Modifier.height(16.dp))

            when {
                isLoading -> AppCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator()
                        Spacer(Modifier.width(12.dp))
                        Text("Loading items…")
                    }
                }

                errorMessage != null -> AppCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Items are unavailable", style = MaterialTheme.typography.titleMedium)
                        Text(
                            errorMessage!!,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = { refreshKey++ }) { Text("Try again") }
                    }
                }

                else -> {
                    Text("Items (${filteredItems.size})", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(12.dp))
                    if (filteredItems.isEmpty()) {
                        AppCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("No matching items", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Try another search or adjust your filters.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TextButton(onClick = {
                                    searchQuery = ""
                                    selectedCategory = "All Categories"
                                    selectedLocation = "All Locations"
                                }) { Text("Clear search and filters") }
                            }
                        }
                    } else {
                        filteredItems.forEach { item ->
                            AppCard(
                                onClick = { onItemSelected(item) },
                                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            item.itemName,
                                            style = MaterialTheme.typography.titleMedium,
                                            modifier = Modifier.weight(1f)
                                        )
                                        StatusBadge(item.status.name)
                                    }
                                    Text(
                                        item.category,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        "Found at ${item.location} · ${item.dateFound}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (item.description.isNotBlank()) {
                                        Text(
                                            item.description,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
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

@Composable
private fun FilterDropdown(
    label: String,
    options: List<String>,
    selectedOption: String,
    onOptionSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Box {
            OutlinedButton(
                onClick = { expanded = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(selectedOption, maxLines = 1)
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option) },
                        onClick = {
                            onOptionSelected(option)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}
