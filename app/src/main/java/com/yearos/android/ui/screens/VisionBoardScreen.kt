package com.yearos.android.ui.screens

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.yearos.android.data.local.VisionItemEntity
import com.yearos.android.domain.CalendarEngine
import com.yearos.android.ui.components.YearOsCard
import com.yearos.android.ui.components.YearOsConfirmationDialog
import com.yearos.android.ui.components.YearOsContextualHeader
import com.yearos.android.ui.components.YearOsDatePickerDialog
import com.yearos.android.ui.components.YearOsEmptyState
import com.yearos.android.ui.components.YearOsFeedbackBanner
import com.yearos.android.ui.components.YearOsGoalSelectorField
import com.yearos.android.ui.components.YearOsTonalBanner
import com.yearos.android.ui.theme.LocalYearOsColors
import com.yearos.android.ui.theme.YearOsRadius
import com.yearos.android.ui.theme.YearOsSpacing
import com.yearos.android.ui.viewmodel.YearOsMainState
import java.io.File
import java.util.UUID

private const val MAX_VISION_IMAGE_BYTES = 20L * 1024L * 1024L

private sealed interface VisionImageCopyResult {
    data class Success(val uri: String) : VisionImageCopyResult
    data class Error(val message: String) : VisionImageCopyResult
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VisionBoardScreen(
    state: YearOsMainState,
    onBack: () -> Unit,
    onToggleTheme: () -> Unit,
    onSaveVisionItem: (
        title: String,
        subtitle: String,
        quoteText: String,
        imageUri: String,
        targetDateIso: String,
        linkedGoalId: Long?,
        targetYear: Int,
    ) -> Unit,
    onSaveVisionItemWithResult: (
        (
            title: String,
            subtitle: String,
            quoteText: String,
            imageUri: String,
            targetDateIso: String,
            linkedGoalId: Long?,
            targetYear: Int,
            onResult: (Boolean, String?) -> Unit,
        ) -> Unit
    )? = null,
    onUpdateVisionImage: (VisionItemEntity, String) -> Unit = { _, _ -> },
    onDeleteVisionItem: (Long) -> Unit,
) {
    val ext = LocalYearOsColors.current
    val context = LocalContext.current
    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    var deleteCandidateId by rememberSaveable { mutableStateOf<Long?>(null) }
    var reselectTargetId by rememberSaveable { mutableStateOf<Long?>(null) }
    var reselectErrorMsg by rememberSaveable { mutableStateOf<String?>(null) }

    val reselectPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { pickedUri ->
        val item = reselectTargetId?.let { id -> state.visionItems.firstOrNull { it.id == id } }
        reselectTargetId = null
        if (pickedUri != null && item != null) {
            when (val res = validateAndCopyImageToInternalStorage(context, pickedUri)) {
                is VisionImageCopyResult.Success -> {
                    reselectErrorMsg = null
                    onUpdateVisionImage(item, res.uri)
                }
                is VisionImageCopyResult.Error -> {
                    reselectErrorMsg = res.message
                }
            }
        }
    }

    val yearItems = remember(state.visionItems, state.currentYear) {
        state.visionItems.filter { it.targetYear == state.currentYear || it.targetYear == 0 }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        YearOsContextualHeader(
            title = "${state.currentYear} Vision Board",
            subtitle = "Private visual & written anchors",
            onBack = onBack,
            isDark = ext.isDark,
            onToggleTheme = onToggleTheme,
            trailingAction = {
                Surface(
                    onClick = { showAddDialog = true },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("vision_add_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Add vision card",
                            tint = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
            },
        )

        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = YearOsSpacing.PageMargin)
                .padding(bottom = YearOsSpacing.Xl),
            verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Lg),
        ) {
            if (!reselectErrorMsg.isNullOrBlank()) {
                YearOsFeedbackBanner(
                    visible = true,
                    message = reselectErrorMsg.orEmpty(),
                    isError = true,
                    onDismiss = { reselectErrorMsg = null },
                )
            }

            if (yearItems.isEmpty()) {
                YearOsEmptyState(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "Design your ${state.currentYear} vision",
                    message = "Add photos or guiding quotes.",
                    actionLabel = "Add first vision card",
                    onAction = { showAddDialog = true },
                )
            } else {
                yearItems.forEach { item ->
                    val linkedGoal = state.allGoals.firstOrNull { it.id == item.linkedGoalId }
                    if (item.quoteText.isNotBlank() && item.imageUri.isBlank()) {
                        YearOsTonalBanner {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top,
                            ) {
                                Text(
                                    text = "\"${item.quoteText}\"",
                                    style = MaterialTheme.typography.titleLarge.copy(fontStyle = FontStyle.Italic),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = { deleteCandidateId = item.id },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("vision_delete_${item.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Remove vision item",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (item.title.isNotBlank()) {
                                Spacer(modifier = Modifier.height(YearOsSpacing.Xs))
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            if (linkedGoal != null || item.targetDateIso.isNotBlank()) {
                                Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                                    verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                                ) {
                                    if (linkedGoal != null) {
                                        VisionMetadataBadge(
                                            text = if (linkedGoal.isArchived) {
                                                "Goal: ${linkedGoal.title} (Archived)"
                                            } else {
                                                "Goal: ${linkedGoal.title}"
                                            },
                                        )
                                    }
                                    if (item.targetDateIso.isNotBlank()) {
                                        VisionMetadataBadge(
                                            text = CalendarEngine.formatShortMonthDayYear(item.targetDateIso),
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        YearOsCard {
                            if (item.imageUri.isNotBlank()) {
                                val photoMissing = remember(item.imageUri) { isLocalVisionImageMissing(item.imageUri) }
                                if (photoMissing) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(YearOsRadius.Lg))
                                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                            .padding(YearOsSpacing.Md)
                                            .testTag("vision_missing_photo_${item.id}"),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Image,
                                                contentDescription = "Missing photo",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(28.dp),
                                            )
                                            Text(
                                                text = "Photo missing on this device",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            Text(
                                                text = "Re-select photo if missing after restore.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Spacer(modifier = Modifier.height(YearOsSpacing.Xs))
                                            OutlinedButton(
                                                onClick = {
                                                    reselectTargetId = item.id
                                                    reselectErrorMsg = null
                                                    reselectPhotoLauncher.launch(
                                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                                    )
                                                },
                                                shape = RoundedCornerShape(YearOsRadius.Full),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("vision_reselect_photo_${item.id}"),
                                            ) {
                                                Text("Re-select photo")
                                            }
                                        }
                                    }
                                } else {
                                    AsyncImage(
                                        model = item.imageUri,
                                        contentDescription = item.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(196.dp)
                                            .clip(RoundedCornerShape(YearOsRadius.Lg)),
                                    )
                                }
                                Spacer(modifier = Modifier.height(YearOsSpacing.Md))
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    if (item.subtitle.isNotBlank()) {
                                        Text(
                                            text = item.subtitle,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (item.quoteText.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(YearOsSpacing.Xs))
                                        Text(
                                            text = "\"${item.quoteText}\"",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { deleteCandidateId = item.id },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("vision_delete_${item.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete vision card",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (linkedGoal != null || item.targetDateIso.isNotBlank()) {
                                Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                                    verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                                ) {
                                    if (linkedGoal != null) {
                                        VisionMetadataBadge(
                                            text = if (linkedGoal.isArchived) {
                                                "Goal: ${linkedGoal.title} (Archived)"
                                            } else {
                                                "Goal: ${linkedGoal.title}"
                                            },
                                        )
                                    }
                                    if (item.targetDateIso.isNotBlank()) {
                                        VisionMetadataBadge(
                                            text = CalendarEngine.formatShortMonthDayYear(item.targetDateIso),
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

    if (showAddDialog) {
        var title by rememberSaveable { mutableStateOf("") }
        var subtitle by rememberSaveable { mutableStateOf("") }
        var quoteText by rememberSaveable { mutableStateOf("") }
        var targetDateIso by rememberSaveable { mutableStateOf("${state.currentYear}-12-31") }
        var localImageUri by rememberSaveable { mutableStateOf("") }
        var linkedGoalId by rememberSaveable { mutableStateOf<Long?>(null) }
        var errorMsg by rememberSaveable { mutableStateOf<String?>(null) }
        var isSaving by remember { mutableStateOf(false) }
        var showVisionDatePicker by remember { mutableStateOf(false) }

        val photoPicker = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia(),
        ) { pickedUri ->
            if (pickedUri != null) {
                when (val res = validateAndCopyImageToInternalStorage(context, pickedUri)) {
                    is VisionImageCopyResult.Success -> {
                        localImageUri = res.uri
                        errorMsg = null
                    }
                    is VisionImageCopyResult.Error -> {
                        localImageUri = ""
                        errorMsg = res.message
                    }
                }
            }
        }

        AlertDialog(
            onDismissRequest = { if (!isSaving) showAddDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Add to Vision Board", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                ) {
                    OutlinedButton(
                        onClick = {
                            if (!isSaving) {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            }
                        },
                        shape = RoundedCornerShape(YearOsRadius.Full),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("vision_pick_photo_button"),
                    ) {
                        Icon(imageVector = Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(YearOsSpacing.Xs))
                        Text(if (localImageUri.isBlank()) "Choose local photo (optional)" else "Photo selected · Change")
                    }
                    OutlinedTextField(
                        value = title,
                        onValueChange = {
                            title = it
                            errorMsg = null
                        },
                        label = { Text("Vision title or theme") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vision_title_input"),
                    )
                    OutlinedTextField(
                        value = subtitle,
                        onValueChange = { subtitle = it },
                        label = { Text("Context / feeling (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = quoteText,
                        onValueChange = {
                            quoteText = it
                            errorMsg = null
                        },
                        label = { Text("Guiding quote (optional)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = targetDateIso,
                        onValueChange = {
                            targetDateIso = it
                            errorMsg = null
                        },
                        label = { Text("Target date (YYYY-MM-DD)") },
                        trailingIcon = {
                            IconButton(
                                onClick = { showVisionDatePicker = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("vision_date_picker"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CalendarToday,
                                    contentDescription = "Pick target date",
                                )
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (state.allGoals.isNotEmpty()) {
                        YearOsGoalSelectorField(
                            goals = state.allGoals,
                            selectedGoalId = linkedGoalId,
                            onSelectGoal = { linkedGoalId = it },
                            label = "Link to goal (optional)",
                        )
                    }
                    if (errorMsg != null) {
                        Text(
                            text = errorMsg!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("vision_dialog_error"),
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { if (!isSaving) showAddDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Cancel") }
            },
            confirmButton = {
                Button(
                    enabled = !isSaving,
                    onClick = {
                        val normalizedDate =
                            if (targetDateIso.isBlank()) "" else CalendarEngine.normalizeDateInput(targetDateIso)
                        when {
                            title.isBlank() && quoteText.isBlank() ->
                                errorMsg = "Add a title or guiding quote."
                            normalizedDate == null ->
                                errorMsg = "Use YYYY-MM-DD date format."
                            else -> {
                                val finalTitle = title.trim().ifBlank { "Guiding Principle" }
                                val callbackSave = onSaveVisionItemWithResult
                                if (callbackSave != null) {
                                    isSaving = true
                                    callbackSave(
                                        finalTitle,
                                        subtitle.trim(),
                                        quoteText.trim(),
                                        localImageUri,
                                        normalizedDate,
                                        linkedGoalId,
                                        state.currentYear,
                                    ) { ok, msg ->
                                        isSaving = false
                                        if (ok) {
                                            showAddDialog = false
                                        } else {
                                            errorMsg = msg ?: "Unable to save vision card."
                                        }
                                    }
                                } else {
                                    onSaveVisionItem(
                                        finalTitle,
                                        subtitle.trim(),
                                        quoteText.trim(),
                                        localImageUri,
                                        normalizedDate,
                                        linkedGoalId,
                                        state.currentYear,
                                    )
                                    showAddDialog = false
                                }
                            }
                        }
                    },
                    shape = RoundedCornerShape(YearOsRadius.Full),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("vision_save_button"),
                ) {
                    Text(if (isSaving) "Saving..." else "Save card")
                }
            },
        )

        if (showVisionDatePicker) {
            YearOsDatePickerDialog(
                initialDateIso = targetDateIso.ifBlank { "${state.currentYear}-12-31" },
                onDateSelected = { pickedIso ->
                    targetDateIso = pickedIso
                    errorMsg = null
                    showVisionDatePicker = false
                },
                onDismiss = { showVisionDatePicker = false },
            )
        }
    }

    if (deleteCandidateId != null) {
        YearOsConfirmationDialog(
            title = "Remove vision item?",
            message = "This removes the card from your Vision Board.",
            confirmLabel = "Remove",
            isDestructive = true,
            onConfirm = {
                deleteCandidateId?.let(onDeleteVisionItem)
                deleteCandidateId = null
            },
            onDismiss = { deleteCandidateId = null },
        )
    }
}

@Composable
private fun VisionMetadataBadge(text: String) {
    val ext = LocalYearOsColors.current
    Surface(
        shape = RoundedCornerShape(YearOsRadius.Full),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, ext.subtleCardBorder),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = YearOsSpacing.Md, vertical = 6.dp),
        )
    }
}

private fun isLocalVisionImageMissing(uriString: String): Boolean {
    if (!uriString.startsWith("file:", ignoreCase = true)) return false
    val path = runCatching { Uri.parse(uriString).path }.getOrNull() ?: return true
    val file = File(path)
    return !file.exists() || file.length() <= 0L
}

private fun validateAndCopyImageToInternalStorage(context: Context, uri: Uri): VisionImageCopyResult {
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { probe ->
            BitmapFactory.decodeStream(probe, null, bounds)
        } ?: return VisionImageCopyResult.Error("Could not read the selected photo.")

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return VisionImageCopyResult.Error("Selected file is not a supported image.")
        }

        val dir = File(context.filesDir, "vision").apply { mkdirs() }
        val file = File(dir, "vision_${UUID.randomUUID()}.jpg")
        var totalCopied = 0L
        val buffer = ByteArray(16 * 1024)
        context.contentResolver.openInputStream(uri)?.use { input ->
            file.outputStream().use { output ->
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    totalCopied += read
                    if (totalCopied > MAX_VISION_IMAGE_BYTES) {
                        file.delete()
                        return VisionImageCopyResult.Error("Image is larger than 20 MB limit.")
                    }
                    output.write(buffer, 0, read)
                }
            }
        } ?: run {
            file.delete()
            return VisionImageCopyResult.Error("Could not copy the selected photo.")
        }
        if (totalCopied <= 0L) {
            file.delete()
            return VisionImageCopyResult.Error("Selected photo is empty.")
        }
        VisionImageCopyResult.Success(Uri.fromFile(file).toString())
    }.getOrElse {
        VisionImageCopyResult.Error("Failed to import photo: ${it.localizedMessage ?: "unknown error"}")
    }
}
