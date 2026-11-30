package com.example.mockup_mobapp.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.FileKitMode
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.mimeType
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.readBytes
import io.github.vinceglb.filekit.size
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.decodeToImageBitmap

private const val MaxEvidenceImages = 3
private const val MaxEvidenceImageBytes = 5 * 1024 * 1024L

/** An already-read image that a dispute form can submit after reserving its Storage path. */
class ClaimDisputeEvidenceImage internal constructor(
    val id: String,
    val fileName: String,
    val mimeType: String,
    val bytes: ByteArray,
    val preview: ImageBitmap
)

/**
 * Shared Android/Desktop picker for private claim-dispute evidence.
 * Selection is hoisted so the future dispute form can use the validated bytes for upload.
 */
@Composable
fun ClaimDisputeEvidencePicker(
    selectedImages: List<ClaimDisputeEvidenceImage>,
    onImagesChanged: (List<ClaimDisputeEvidenceImage>) -> Unit,
    modifier: Modifier = Modifier
) {
    var isProcessing by remember { mutableStateOf(false) }
    var validationMessage by remember { mutableStateOf<String?>(null) }
    val coroutineScope = rememberCoroutineScope()
    val remainingSlots = (MaxEvidenceImages - selectedImages.size).coerceAtLeast(0)

    val picker = rememberFilePickerLauncher(
        type = FileKitType.File("jpg", "jpeg", "png", "webp"),
        mode = FileKitMode.Multiple(maxItems = remainingSlots.coerceAtLeast(1)),
        onError = { validationMessage = "Couldn't open the image picker. Please try again." },
        onResult = { files ->
            // FileKit returns null when the user cancels. Keep the current selection as-is.
            if (!files.isNullOrEmpty()) {
                coroutineScope.launch {
                    isProcessing = true
                    validationMessage = null
                    try {
                        val updatedImages = selectedImages.toMutableList()
                        val errors = mutableListOf<String>()

                        for (file in files.take(remainingSlots)) {
                            when (val result = readValidatedEvidenceImage(file)) {
                                is EvidenceImageReadResult.Invalid -> errors += result.message
                                is EvidenceImageReadResult.Valid -> {
                                    if (updatedImages.any { it.bytes.contentEquals(result.image.bytes) }) {
                                        errors += "${result.image.fileName}: this image is already selected."
                                    } else if (updatedImages.size < MaxEvidenceImages) {
                                        updatedImages += result.image
                                    }
                                }
                            }
                        }

                        if (updatedImages.size != selectedImages.size) {
                            onImagesChanged(updatedImages)
                        }
                        validationMessage = errors.takeIf { it.isNotEmpty() }?.joinToString("\n")
                    } finally {
                        isProcessing = false
                    }
                }
            }
        }
    )

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Evidence images", style = MaterialTheme.typography.titleMedium)
            Text(
                "${selectedImages.size.coerceAtMost(MaxEvidenceImages)} / $MaxEvidenceImages",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            "JPEG, PNG, or WebP - up to 5 MB each",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Button(
            onClick = {
                validationMessage = null
                picker.launch()
            },
            enabled = remainingSlots > 0 && !isProcessing
        ) {
            Text(if (remainingSlots == 0) "Maximum images selected" else "Choose images")
        }

        if (isProcessing) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator()
                Text("Checking selected images...", style = MaterialTheme.typography.bodyMedium)
            }
        }

        validationMessage?.let { message ->
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }

        if (selectedImages.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(selectedImages, key = { it.id }) { image ->
                    AppCard(modifier = Modifier.width(190.dp)) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Image(
                                bitmap = image.preview,
                                contentDescription = "Preview of ${image.fileName}",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(132.dp)
                                    .clip(RoundedCornerShape(10.dp)),
                                contentScale = ContentScale.Crop
                            )
                            Text(
                                text = image.fileName,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${formatEvidenceSize(image.bytes.size.toLong())} - ${image.mimeType}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = {
                                    onImagesChanged(selectedImages.filterNot { it.id == image.id })
                                },
                                enabled = !isProcessing
                            ) {
                                Text("Remove")
                            }
                        }
                    }
                }
            }
        }
    }
}

private sealed interface EvidenceImageReadResult {
    data class Valid(val image: ClaimDisputeEvidenceImage) : EvidenceImageReadResult
    data class Invalid(val message: String) : EvidenceImageReadResult
}

private suspend fun readValidatedEvidenceImage(file: PlatformFile): EvidenceImageReadResult {
    var fileName = "Selected image"
    return try {
        fileName = file.name
        val extension = fileName.substringAfterLast('.', "").lowercase()
        val extensionMime = when (extension) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            else -> return EvidenceImageReadResult.Invalid(
                "$fileName: choose a JPEG, PNG, or WebP image."
            )
        }

        val reportedSize = file.size()
        if (reportedSize < 0L) {
            return EvidenceImageReadResult.Invalid("$fileName: file size is unavailable, so it can't be checked safely.")
        }
        if (reportedSize == 0L) {
            return EvidenceImageReadResult.Invalid("$fileName: the image is empty.")
        }
        if (reportedSize > MaxEvidenceImageBytes) {
            return EvidenceImageReadResult.Invalid("$fileName: images must be no larger than 5 MB.")
        }

        val reportedMime = file.mimeType()
            ?.toString()
            ?.substringBefore(';')
            ?.trim()
            ?.lowercase()
            ?.let { if (it == "image/jpg") "image/jpeg" else it }

        val bytes = file.readBytes()
        if (bytes.isEmpty()) {
            return EvidenceImageReadResult.Invalid("$fileName: the image is empty.")
        }
        if (bytes.size.toLong() > MaxEvidenceImageBytes) {
            return EvidenceImageReadResult.Invalid("$fileName: images must be no larger than 5 MB.")
        }
        if (bytes.size.toLong() != reportedSize) {
            return EvidenceImageReadResult.Invalid("$fileName: its size changed while being read. Please choose it again.")
        }

        val contentMime = detectImageMimeType(bytes)
            ?: return EvidenceImageReadResult.Invalid("$fileName: the file contents aren't a supported image.")
        if (contentMime != extensionMime) {
            return EvidenceImageReadResult.Invalid("$fileName: the file extension doesn't match its image contents.")
        }
        if (reportedMime != null && reportedMime != contentMime) {
            return EvidenceImageReadResult.Invalid("$fileName: the reported image type doesn't match its contents.")
        }

        val preview = bytes.decodeToImageBitmap()
        EvidenceImageReadResult.Valid(
            ClaimDisputeEvidenceImage(
                id = "${kotlin.random.Random.nextLong()}-${bytes.contentHashCode()}",
                fileName = fileName,
                mimeType = contentMime,
                bytes = bytes,
                preview = preview
            )
        )
    } catch (exception: CancellationException) {
        throw exception
    } catch (_: Exception) {
        EvidenceImageReadResult.Invalid("$fileName: couldn't read or preview this image. Please try another file.")
    }
}

private fun detectImageMimeType(bytes: ByteArray): String? {
    fun unsigned(index: Int): Int = bytes[index].toInt() and 0xFF

    if (bytes.size >= 3 && unsigned(0) == 0xFF && unsigned(1) == 0xD8 && unsigned(2) == 0xFF) {
        return "image/jpeg"
    }
    if (bytes.size >= 8 &&
        unsigned(0) == 0x89 && unsigned(1) == 0x50 && unsigned(2) == 0x4E && unsigned(3) == 0x47 &&
        unsigned(4) == 0x0D && unsigned(5) == 0x0A && unsigned(6) == 0x1A && unsigned(7) == 0x0A
    ) {
        return "image/png"
    }
    if (bytes.size >= 12 &&
        bytes.copyOfRange(0, 4).decodeToString() == "RIFF" &&
        bytes.copyOfRange(8, 12).decodeToString() == "WEBP"
    ) {
        return "image/webp"
    }
    return null
}

private fun formatEvidenceSize(sizeBytes: Long): String =
    "${(sizeBytes / 1024.0 / 1024.0 * 100).toInt() / 100.0} MB"
