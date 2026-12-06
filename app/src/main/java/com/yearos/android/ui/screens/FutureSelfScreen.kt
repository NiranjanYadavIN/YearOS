package com.yearos.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MailOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.yearos.android.data.local.FutureCapsuleEntity
import com.yearos.android.domain.CalendarEngine
import com.yearos.android.ui.components.YearOsCard
import com.yearos.android.ui.components.YearOsConfirmationDialog
import com.yearos.android.ui.components.YearOsContextualHeader
import com.yearos.android.ui.components.YearOsDatePickerDialog
import com.yearos.android.ui.components.YearOsEmptyState
import com.yearos.android.ui.components.YearOsPillChip
import com.yearos.android.ui.components.YearOsPrimaryButton
import com.yearos.android.ui.theme.LocalYearOsColors
import com.yearos.android.ui.theme.MonoLabelTextStyle
import com.yearos.android.ui.theme.YearOsRadius
import com.yearos.android.ui.theme.YearOsSpacing
import com.yearos.android.ui.viewmodel.YearOsMainState

@Composable
fun FutureSelfScreen(
    state: YearOsMainState,
    onBack: () -> Unit,
    onToggleTheme: () -> Unit,
    onSealCapsule: (title: String, letterBody: String, promise: String, unlockDateIso: String) -> Unit,
    onOpenCapsule: (FutureCapsuleEntity) -> Unit,
    onDeleteCapsule: (Long) -> Unit = {},
) {
    val ext = LocalYearOsColors.current
    val defaultUnlock = remember(state.todayIso) { CalendarEngine.addMonths(state.todayIso, 6) }

    var title by remember { mutableStateOf("") }
    var letterBody by remember { mutableStateOf("") }
    var promise by remember { mutableStateOf("") }
    var unlockDateIso by remember { mutableStateOf(defaultUnlock) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var readingCapsule by remember { mutableStateOf<FutureCapsuleEntity?>(null) }
    var showUnlockDatePicker by remember { mutableStateOf(false) }
    var deleteCandidateCapsule by remember { mutableStateOf<FutureCapsuleEntity?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        YearOsContextualHeader(
            title = "Future Self",
            subtitle = "On-device time capsules",
            onBack = onBack,
            isDark = ext.isDark,
            onToggleTheme = onToggleTheme,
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
            // Compose Time Capsule
            YearOsCard {
                Text(
                    text = "Write a letter to your future self",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        errorMsg = null
                    },
                    label = { Text("Capsule title") },
                    placeholder = { Text("e.g., Mid-year check-in") },
                    singleLine = true,
                    shape = RoundedCornerShape(YearOsRadius.Md),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("capsule_title_input"),
                )
                Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                OutlinedTextField(
                    value = letterBody,
                    onValueChange = {
                        letterBody = it
                        errorMsg = null
                    },
                    label = { Text("Letter") },
                    placeholder = { Text("Message for your future self...") },
                    minLines = 4,
                    shape = RoundedCornerShape(YearOsRadius.Md),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("capsule_body_input"),
                )
                Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                OutlinedTextField(
                    value = promise,
                    onValueChange = { promise = it },
                    label = { Text("One promise to keep (optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(YearOsRadius.Md),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("capsule_promise_input"),
                )
                Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                ) {
                    YearOsPillChip(
                        label = "+3 months",
                        selected = unlockDateIso == CalendarEngine.addMonths(state.todayIso, 3),
                        onClick = { unlockDateIso = CalendarEngine.addMonths(state.todayIso, 3) },
                        modifier = Modifier.weight(1f),
                    )
                    YearOsPillChip(
                        label = "+6 months",
                        selected = unlockDateIso == CalendarEngine.addMonths(state.todayIso, 6),
                        onClick = { unlockDateIso = CalendarEngine.addMonths(state.todayIso, 6) },
                        modifier = Modifier.weight(1f),
                    )
                    YearOsPillChip(
                        label = "+1 year",
                        selected = unlockDateIso == CalendarEngine.addYears(state.todayIso, 1),
                        onClick = { unlockDateIso = CalendarEngine.addYears(state.todayIso, 1) },
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                OutlinedTextField(
                    value = unlockDateIso,
                    onValueChange = {
                        unlockDateIso = it
                        errorMsg = null
                    },
                    label = { Text("Unlock date (YYYY-MM-DD)") },
                    trailingIcon = {
                        IconButton(
                            onClick = { showUnlockDatePicker = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("capsule_unlock_date_picker"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarToday,
                                contentDescription = "Pick unlock date",
                            )
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(YearOsRadius.Md),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("capsule_unlock_date_input"),
                )
                if (errorMsg != null) {
                    Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                    Text(errorMsg!!, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                }
                Spacer(modifier = Modifier.height(YearOsSpacing.Md))
                YearOsPrimaryButton(
                    text = "Seal capsule",
                    onClick = {
                        val normalizedUnlock = CalendarEngine.normalizeDateInput(unlockDateIso)
                        when {
                            title.isBlank() -> errorMsg = "Give your capsule a title."
                            letterBody.isBlank() -> errorMsg = "Write a letter before sealing."
                            normalizedUnlock == null ->
                                errorMsg = "Enter a valid unlock date (YYYY-MM-DD)."
                            normalizedUnlock <= state.todayIso ->
                                errorMsg = "Unlock date must be after today."
                            else -> {
                                onSealCapsule(title, letterBody, promise, normalizedUnlock)
                                title = ""
                                letterBody = ""
                                promise = ""
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("capsule_seal_button"),
                )
            }

            // Capsule Vault
            Text(
                text = "Sealed & unlocked capsules (${state.futureCapsules.size})",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )

            if (state.futureCapsules.isEmpty()) {
                YearOsEmptyState(
                    icon = Icons.Rounded.MailOutline,
                    title = "No time capsules yet",
                    message = "Seal a note to open later.",
                )
            } else {
                state.futureCapsules.forEach { capsule ->
                    val canUnlock = capsule.unlockDateIso <= state.todayIso || capsule.isOpened
                    val daysRemaining = CalendarEngine.daysBetween(state.todayIso, capsule.unlockDateIso)

                    YearOsCard(
                        onClick = if (canUnlock) {
                            {
                                if (!capsule.isOpened) onOpenCapsule(capsule)
                                readingCapsule = capsule
                            }
                        } else null,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = capsule.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = if (canUnlock) {
                                        "Ready · Written ${CalendarEngine.formatShortMonthDayYear(capsule.writtenDateIso)}"
                                    } else {
                                        "Unlocks ${CalendarEngine.formatShortMonthDayYear(capsule.unlockDateIso)} (in $daysRemaining days)"
                                    },
                                    style = MonoLabelTextStyle,
                                    color = if (canUnlock) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(
                                imageVector = if (canUnlock) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                                contentDescription = if (canUnlock) "Unlocked capsule" else "Sealed capsule",
                                tint = if (canUnlock) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp),
                            )
                            IconButton(
                                onClick = { deleteCandidateCapsule = capsule },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("capsule_delete_button_${capsule.id}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete capsule ${capsule.title}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (readingCapsule != null) {
        val c = readingCapsule!!
        AlertDialog(
            onDismissRequest = { readingCapsule = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(c.title, style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm)) {
                    Text(
                        text = "Written ${CalendarEngine.formatShortMonthDayYear(c.writtenDateIso)}",
                        style = MonoLabelTextStyle,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(text = c.letterBody, style = MaterialTheme.typography.bodyLarge)
                    if (c.promise.isNotBlank()) {
                        Text(
                            text = "Promise: ${c.promise}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { readingCapsule = null },
                    shape = RoundedCornerShape(YearOsRadius.Full),
                ) {
                    Text("Close")
                }
            },
        )
    }

    if (showUnlockDatePicker) {
        YearOsDatePickerDialog(
            initialDateIso = unlockDateIso,
            onDateSelected = { pickedIso ->
                unlockDateIso = pickedIso
                errorMsg = null
                showUnlockDatePicker = false
            },
            onDismiss = { showUnlockDatePicker = false },
        )
    }

    deleteCandidateCapsule?.let { target ->
        YearOsConfirmationDialog(
            title = "Delete time capsule?",
            message = "This permanently removes \"${target.title}\" from this device.",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                onDeleteCapsule(target.id)
                deleteCandidateCapsule = null
            },
            onDismiss = { deleteCandidateCapsule = null },
        )
    }
}
