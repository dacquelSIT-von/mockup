
package com.example.mockup_mobapp.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

import com.example.mockup_mobapp.data.model.FoundItem
import com.example.mockup_mobapp.data.model.ItemStatus
import com.example.mockup_mobapp.data.model.ReportType
import com.example.mockup_mobapp.domain.repository.FoundItemRepository
import com.example.mockup_mobapp.ui.components.AppCard

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

internal fun currentLocalDate(): LocalDate =
    Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date

internal fun foundDateValidationError(value: String, today: LocalDate): String? {
    if (value.isBlank()) return "Date Found is required."
    if (!value.matches(Regex("\\d{4}/\\d{2}/\\d{2}"))) {
        return "Enter a valid date in YYYY/MM/DD format."
    }

    val date = try {
        LocalDate.parse(value.replace('/', '-'))
    } catch (_: IllegalArgumentException) {
        return "Enter a valid calendar date."
    }

    return if (date > today) "Date Found cannot be in the future." else null
}

@Composable
fun ReportItemScreen(
    repository: FoundItemRepository,
    onGoHome: () -> Unit
) {
    var showSuccessDialog by remember {
        mutableStateOf(false)
    }

    val coroutineScope = rememberCoroutineScope()

    var itemName by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var dateFound by remember { mutableStateOf(TextFieldValue("")) }
    var dateError by remember { mutableStateOf<String?>(null) }
    var contactDetails by remember { mutableStateOf("") }

    var categoryExpanded by remember { mutableStateOf(false) }
    var formMessage by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }

    val categories = listOf(
        "Electronics",
        "Bags",
        "IDs",
        "Clothing",
        "Accessories",
        "Other"
    )

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = androidx.compose.ui.Alignment.TopCenter
    ) {
      Column(
        modifier = Modifier
            .widthIn(max = 760.dp)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
      ) {

        Text(
            text = "Report a Found Item",
            style = MaterialTheme.typography.headlineMedium
        )

        Text(
            "Share a few details so the item can be identified and returned.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        AppCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("Item information", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = itemName,
                    onValueChange = { itemName = it },
                    label = { Text("Item name *") },
                    placeholder = { Text("e.g., Black wallet") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Category *", style = MaterialTheme.typography.labelLarge)
                    Box {
                        OutlinedButton(
                            onClick = { categoryExpanded = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (category.isEmpty()) "Choose a category" else category)
                        }
                        DropdownMenu(
                            expanded = categoryExpanded,
                            onDismissRequest = { categoryExpanded = false }
                        ) {
                            categories.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option) },
                                    onClick = {
                                        category = option
                                        categoryExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optional)") },
                    placeholder = { Text("Color, brand, or other identifying details") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3
                )
            }
        }

        AppCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("Where and when", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("Where was it found? *") },
                    placeholder = { Text("Building, room, or area") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = dateFound,
                    onValueChange = { input ->

                        val isDeleting =
                            input.text.length < dateFound.text.length

                        val digits = input.text
                            .filter { it.isDigit() }
                            .take(8)

                        val formattedDate = buildString {
                            digits.forEachIndexed { index, char ->
                                append(char)

                                if (
                                    !isDeleting &&
                                    (index == 3 || index == 5) &&
                                    index < digits.lastIndex
                                ) {
                                    append('/')
                                }
                            }
                        }

                        val digitsBeforeCursor = input.text
                            .take(input.selection.start)
                            .count { it.isDigit() }
                            .coerceAtMost(digits.length)

                        val cursorPosition = digitsBeforeCursor +
                            (if (digitsBeforeCursor >= 4) 1 else 0) +
                            (if (digitsBeforeCursor >= 6) 1 else 0)

                        dateFound = TextFieldValue(
                            text = formattedDate,
                            selection = TextRange(cursorPosition)
                        )
                        if (dateError != null) {
                            dateError = foundDateValidationError(formattedDate, currentLocalDate())
                        }
                    },
                    label = { Text("Date found *") },
                    placeholder = { Text("YYYY/MM/DD") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                dateError?.let { message ->
                    Text(
                        text = message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        AppCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Handover details", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = contactDetails,
                    onValueChange = { contactDetails = it },
                    label = { Text("Contact details (optional)") },
                    placeholder = { Text("Safe contact or handover instructions") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
                Text(
                    "Avoid sharing private phone numbers or sensitive personal information publicly.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        AppCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Photo upload unavailable", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Photo uploads are not available yet. You can submit this report without a photo.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Button(
            onClick = {
                formMessage = ""
                dateError = foundDateValidationError(dateFound.text, currentLocalDate())

                if (
                    itemName.isBlank() ||
                    category.isBlank() ||
                    location.isBlank()
                ) {
                    formMessage =
                        "Please complete all required fields."
                } else if (dateError != null) {
                    // Date validation is shown inline; do not submit invalid dates.
                } else {
                    coroutineScope.launch {
                        isSubmitting = true

                        try {
                            val newItem = FoundItem(
                                id = "item-${kotlin.random.Random.nextLong()}",
                                itemName = itemName.trim(),
                                category = category,
                                description = description.trim(),
                                location = location.trim(),
                                dateFound = dateFound.text.replace('/', '-'),
                                reportType = ReportType.FOUND,
                                status = ItemStatus.AVAILABLE
                            )

                            repository.addFoundItem(newItem)

                            showSuccessDialog = true

                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            formMessage =
                                "Unable to submit your report. Please check your connection and try again."
                        } finally {
                            isSubmitting = false
                        }
                    }
                }
            },
            enabled = !isSubmitting,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (isSubmitting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Submitting...")
            } else {
                Text("Submit Report")
            }
        }

        if (formMessage.isNotEmpty()) {
            Text(
                text = formMessage,
                color = MaterialTheme.colorScheme.error
            )
        }
      }
    }

    if (showSuccessDialog) {
        AlertDialog(
            onDismissRequest = {
                showSuccessDialog = false
            },
            title = {
                Text("Report Submitted!")
            },
            text = {
                Text(
                    "Your found item has been successfully submitted."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSuccessDialog = false
                        onGoHome()
                    }
                ) {
                    Text("Back to Home")
                }
            }
        )
    }
}
