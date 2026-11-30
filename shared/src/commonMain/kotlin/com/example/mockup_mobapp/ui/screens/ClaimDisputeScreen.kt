package com.example.mockup_mobapp.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.mockup_mobapp.data.model.ClaimDisputeStatus
import com.example.mockup_mobapp.data.model.UserRole
import com.example.mockup_mobapp.domain.repository.ClaimDisputeRepository
import com.example.mockup_mobapp.domain.repository.ClaimDisputeUploadException
import com.example.mockup_mobapp.ui.components.AppCard
import com.example.mockup_mobapp.ui.components.ClaimDisputeEvidenceImage
import com.example.mockup_mobapp.ui.components.ClaimDisputeEvidencePicker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val MinExplanationLength = 10
private const val MaxExplanationLength = 5000

@Composable
fun ClaimDisputeScreen(
    itemId: String,
    currentUserId: String,
    userRole: UserRole,
    repository: ClaimDisputeRepository,
    onBack: () -> Unit,
    onSubmitted: () -> Unit
) {
    if (userRole != UserRole.STUDENT) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier.widthIn(max = 700.dp).fillMaxWidth().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text("Claim dispute", style = MaterialTheme.typography.headlineMedium)
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("This action is available to students only.", style = MaterialTheme.typography.bodyLarge)
                        OutlinedButton(onClick = onBack) { Text("Back to item") }
                    }
                }
            }
        }
        return
    }

    var explanation by remember(itemId, currentUserId) { mutableStateOf("") }
    var evidenceImages by remember(itemId, currentUserId) { mutableStateOf<List<ClaimDisputeEvidenceImage>>(emptyList()) }
    var uploadedImageIds by remember(itemId, currentUserId) { mutableStateOf<Set<String>>(emptySet()) }
    var disputeDraftId by remember(itemId, currentUserId) { mutableStateOf<String?>(null) }
    var isSubmitting by remember(itemId, currentUserId) { mutableStateOf(false) }
    var showValidation by remember(itemId, currentUserId) { mutableStateOf(false) }
    var progressMessage by remember(itemId, currentUserId) { mutableStateOf<String?>(null) }
    var errorMessage by remember(itemId, currentUserId) { mutableStateOf<String?>(null) }
    var submissionComplete by remember(itemId, currentUserId) { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(submissionComplete) {
        if (submissionComplete) {
            delay(1200)
            onSubmitted()
        }
    }

    val trimmedExplanation = explanation.trim()
    val explanationError = when {
        trimmedExplanation.length < MinExplanationLength && (showValidation || explanation.isNotEmpty()) ->
            "Enter at least 10 characters to explain your concern."
        trimmedExplanation.length > MaxExplanationLength -> "Your explanation must be no more than 5,000 characters."
        else -> null
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Report a concern", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Tell us why you believe the pending claim may be suspicious. Claimant details are kept private.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (submissionComplete) {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Dispute submitted", style = MaterialTheme.typography.titleLarge)
                        Text("Your concern has been submitted for staff review.", style = MaterialTheme.typography.bodyMedium)
                        Text("Returning to the item...", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedButton(onClick = onSubmitted) { Text("Return to item") }
                    }
                }
            } else {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text("Your explanation", style = MaterialTheme.typography.titleLarge)
                        OutlinedTextField(
                            value = explanation,
                            onValueChange = { value -> explanation = value.take(MaxExplanationLength) },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 5,
                            enabled = !isSubmitting && disputeDraftId == null,
                            label = { Text("What concerns you about this claim?") },
                            placeholder = { Text("Describe what seems suspicious or incorrect.") },
                            isError = explanationError != null,
                            supportingText = {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        explanationError ?: "Minimum: 10 characters. Maximum: 5,000 characters.",
                                        color = if (explanationError != null) MaterialTheme.colorScheme.error
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        "${trimmedExplanation.length} / 5,000 characters (minimum 10)",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        )
                        Text("Evidence (optional)", style = MaterialTheme.typography.titleMedium)
                        ClaimDisputeEvidencePicker(
                            selectedImages = evidenceImages,
                            onImagesChanged = { updated ->
                                val uploadedWereRemoved = evidenceImages.any { current ->
                                    current.id in uploadedImageIds && updated.none { it.id == current.id }
                                }
                                if (uploadedWereRemoved) {
                                    errorMessage = "Evidence already uploaded to this draft cannot be removed. Continue the retry to finish submitting it."
                                } else {
                                    evidenceImages = updated
                                    errorMessage = null
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                progressMessage?.let { message ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator()
                        Spacer(Modifier.width(12.dp))
                        Text(message, style = MaterialTheme.typography.bodyMedium)
                    }
                }

                errorMessage?.let { message ->
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            message,
                            modifier = Modifier.padding(16.dp),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onBack,
                        enabled = !isSubmitting,
                        modifier = Modifier.weight(1f)
                    ) { Text("Cancel") }
                    Button(
                        onClick = {
                            showValidation = true
                            if (trimmedExplanation.length !in MinExplanationLength..MaxExplanationLength || isSubmitting) {
                                return@Button
                            }
                            coroutineScope.launch {
                                isSubmitting = true
                                errorMessage = null
                                var submissionStage = "draft creation"
                                try {
                                    progressMessage = "Preparing your dispute..."
                                    val id = disputeDraftId ?: repository
                                        .createOrResumeDraft(itemId, trimmedExplanation)
                                        .also { disputeDraftId = it }

                                    val pendingImages = evidenceImages.filterNot { it.id in uploadedImageIds }
                                    submissionStage = "evidence reservation/upload"
                                    pendingImages.forEachIndexed { index, image ->
                                        progressMessage = "Uploading evidence ${index + 1} of ${pendingImages.size}..."
                                        try {
                                            repository.uploadEvidence(
                                                disputeId = id,
                                                mimeType = image.mimeType,
                                                bytes = image.bytes
                                            )
                                            uploadedImageIds = uploadedImageIds + image.id
                                        } catch (exception: ClaimDisputeUploadException) {
                                            if (exception.uploadedEvidence != null) {
                                                uploadedImageIds = uploadedImageIds + image.id
                                            }
                                            throw exception
                                        }
                                    }

                                    progressMessage = "Submitting your dispute..."
                                    submissionStage = "finalization"
                                    try {
                                        repository.finalizeDispute(id)
                                    } catch (finalizeException: CancellationException) {
                                        throw finalizeException
                                    } catch (finalizeException: Exception) {
                                        // Finalization may have committed even if reading its response failed.
                                        // Confirm the persisted status before showing a retry error.
                                        val savedDispute = try {
                                            repository.getMyDisputes().firstOrNull { it.id == id }
                                        } catch (readException: Exception) {
                                            println("Claim dispute finalization status check failed.")
                                            readException.printStackTrace()
                                            null
                                        }
                                        if (savedDispute == null || savedDispute.status == ClaimDisputeStatus.DRAFT) {
                                            throw finalizeException
                                        }
                                    }
                                    progressMessage = null
                                    submissionComplete = true
                                } catch (exception: CancellationException) {
                                    throw exception
                                } catch (exception: Exception) {
                                    println("Claim dispute submission failed during $submissionStage.")
                                    exception.printStackTrace()
                                    errorMessage = when {
                                        exception is ClaimDisputeUploadException -> exception.message
                                            ?: "An evidence image could not be uploaded. Your draft is saved; please retry."
                                        submissionStage == "draft creation" ->
                                            "We couldn't prepare your dispute. Please check your connection and try again. Any existing draft is preserved."
                                        submissionStage == "finalization" ->
                                            "Your draft and uploaded evidence are saved, but the dispute could not be submitted. Retry to continue."
                                        else ->
                                            "An evidence image could not be uploaded. Your draft and completed uploads are saved; please retry."
                                    }
                                    progressMessage = null
                                } finally {
                                    isSubmitting = false
                                }
                            }
                        },
                        enabled = !isSubmitting,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (isSubmitting) "Submitting..." else "Submit concern")
                    }
                }
            }
        }
    }
}
