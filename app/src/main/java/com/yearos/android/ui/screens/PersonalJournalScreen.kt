package com.yearos.android.ui.screens

import android.content.Intent
import android.provider.Settings
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.yearos.android.data.local.JournalEntryEntity
import com.yearos.android.domain.CalendarEngine
import com.yearos.android.ui.components.YearOsCard
import com.yearos.android.ui.components.YearOsConfirmationDialog
import com.yearos.android.ui.components.YearOsContextualHeader
import com.yearos.android.ui.components.YearOsEmptyState
import com.yearos.android.ui.components.YearOsPillChip
import com.yearos.android.ui.components.YearOsPrimaryButton
import com.yearos.android.ui.components.YearOsTonalBanner
import com.yearos.android.ui.theme.LocalYearOsColors
import com.yearos.android.ui.theme.YearOsRadius
import com.yearos.android.ui.theme.YearOsSpacing
import com.yearos.android.ui.viewmodel.YearOsMainState
import com.yearos.android.util.BiometricHelper

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PersonalJournalScreen(
    state: YearOsMainState,
    onBack: () -> Unit,
    onToggleTheme: () -> Unit,
    onUnlockJournal: () -> Unit,
    onSaveEntry: (
        mood: String,
        promptText: String,
        content: String,
        gratitudeNote: String,
        entryId: Long,
        dateIso: String,
        createdAtMillis: Long,
        onResult: (Boolean, String?) -> Unit,
    ) -> Unit,
    onDraftChanged: (mood: String, promptIndex: Int, content: String, gratitude: String) -> Unit = { _, _, _, _ -> },
    onDeleteEntry: (Long) -> Unit,
) {
    val ext = LocalYearOsColors.current
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val lockEnabled = state.preferences.biometricJournalLock
    val requiresLock = lockEnabled && !state.isJournalUnlocked
    val authAvailable = remember(context) { BiometricHelper.isAuthenticationAvailable(context) }

    DisposableEffect(activity, lockEnabled) {
        val window = activity?.window
        if (window != null && lockEnabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose {
            if (window != null && lockEnabled) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    var lockError by remember { mutableStateOf<String?>(null) }
    val moods = listOf("Grounded", "Focused", "Tired", "Grateful")
    val prompts = listOf(
        "What felt surprisingly easy today, and what drained your energy?",
        "What small win today deserves recognition before tomorrow begins?",
        "Where did your time match your true priorities today?",
        "What can you gently release tonight?",
    )

    var selectedMood by remember { mutableStateOf("Grounded") }
    var promptIdx by remember { mutableIntStateOf(0) }
    var contentDraft by remember { mutableStateOf("") }
    var gratitudeDraft by remember { mutableStateOf("") }
    var hydratedForSession by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }
    var isSavingNew by remember { mutableStateOf(false) }
    var deleteCandidateId by remember { mutableStateOf<Long?>(null) }
    var editingEntry by remember { mutableStateOf<JournalEntryEntity?>(null) }

    // Hydrate private draft ONLY when unlocked; wipe in-memory UI draft immediately if re-locked.
    LaunchedEffect(requiresLock, state.journalDraft) {
        if (requiresLock) {
            hydratedForSession = false
            selectedMood = "Grounded"
            promptIdx = 0
            contentDraft = ""
            gratitudeDraft = ""
            searchQuery = ""
            validationError = null
            editingEntry = null
            deleteCandidateId = null
        } else if (!hydratedForSession) {
            val saved = state.journalDraft
            selectedMood = saved.mood.takeIf { it in moods } ?: "Grounded"
            promptIdx = saved.promptIndex.coerceIn(0, prompts.lastIndex)
            contentDraft = saved.content
            gratitudeDraft = saved.gratitude
            hydratedForSession = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        YearOsContextualHeader(
            title = "Personal Journal",
            subtitle = "On-device private reflection",
            onBack = onBack,
            isDark = ext.isDark,
            onToggleTheme = onToggleTheme,
        )

        if (requiresLock) {
            Box(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize()
                    .padding(YearOsSpacing.PageMargin),
                contentAlignment = Alignment.Center,
            ) {
                YearOsCard {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Md),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "Locked",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp),
                        )
                        Text(
                            text = "Journal Locked",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (authAvailable) {
                                "Unlock with biometrics or device screen lock."
                            } else {
                                "Device lock is enabled, but no screen lock or biometric is currently set on this device."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (lockError != null) {
                            Text(
                                text = lockError!!,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.testTag("journal_lock_error_text"),
                            )
                        }
                        if (activity != null && BiometricHelper.isAuthenticationAvailable(context)) {
                            YearOsPrimaryButton(
                                text = "Unlock journal",
                                onClick = {
                                    BiometricHelper.authenticate(
                                        activity = activity,
                                        onSuccess = {
                                            lockError = null
                                            onUnlockJournal()
                                        },
                                        onCancelled = {
                                            lockError = null
                                        },
                                        onError = { err -> lockError = err },
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("journal_unlock_button"),
                            )
                        } else {
                            YearOsPrimaryButton(
                                text = "Open Security Settings",
                                icon = Icons.Rounded.Settings,
                                onClick = {
                                    val opened = runCatching {
                                        context.startActivity(
                                            Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            },
                                        )
                                    }.isSuccess
                                    if (!opened) {
                                        val fallbackOpened = runCatching {
                                            context.startActivity(
                                                Intent(Settings.ACTION_SETTINGS).apply {
                                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                },
                                            )
                                        }.isSuccess
                                        if (!fallbackOpened) {
                                            lockError = "Open Android Settings > Security to set a screen lock or biometric."
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("journal_open_settings_button"),
                            )
                        }
                    }
                }
            }
            return@Column
        }

        val filteredEntries = remember(state.journalEntries, searchQuery) {
            val q = searchQuery.trim()
            if (q.isEmpty()) state.journalEntries
            else state.journalEntries.filter {
                it.content.contains(q, ignoreCase = true) ||
                    it.gratitudeNote.contains(q, ignoreCase = true) ||
                    it.mood.contains(q, ignoreCase = true) ||
                    it.promptText.contains(q, ignoreCase = true)
            }
        }

        LazyColumn(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .imePadding()
                .windowInsetsPadding(WindowInsets.navigationBars),
            contentPadding = PaddingValues(
                start = YearOsSpacing.PageMargin,
                end = YearOsSpacing.PageMargin,
                top = YearOsSpacing.Sm,
                bottom = YearOsSpacing.Xl,
            ),
            verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Lg),
        ) {
            item(key = "mood_chips") {
                Column(verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm)) {
                    Text(
                        text = "Current mood",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                        verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                    ) {
                        moods.forEach { mood ->
                            YearOsPillChip(
                                label = mood,
                                selected = selectedMood == mood,
                                onClick = {
                                    selectedMood = mood
                                    onDraftChanged(mood, promptIdx, contentDraft, gratitudeDraft)
                                },
                                modifier = Modifier.testTag("journal_mood_${mood.lowercase()}"),
                            )
                        }
                    }
                }
            }

            item(key = "guided_prompt") {
                YearOsTonalBanner {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "GUIDED PROMPT",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        TextButton(
                            onClick = {
                                val nextIdx = (promptIdx + 1) % prompts.size
                                promptIdx = nextIdx
                                onDraftChanged(selectedMood, nextIdx, contentDraft, gratitudeDraft)
                            },
                            modifier = Modifier.testTag("journal_next_prompt_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(" Another")
                        }
                    }
                    Text(
                        text = prompts[promptIdx],
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }

            item(key = "writing_card") {
                YearOsCard {
                    OutlinedTextField(
                        value = contentDraft,
                        onValueChange = {
                            contentDraft = it
                            validationError = null
                            onDraftChanged(selectedMood, promptIdx, it, gratitudeDraft)
                        },
                        label = { Text("Reflection") },
                        placeholder = { Text("Write freely...") },
                        minLines = 5,
                        shape = RoundedCornerShape(YearOsRadius.Md),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("journal_content_input"),
                    )
                    Spacer(modifier = Modifier.height(YearOsSpacing.Md))
                    OutlinedTextField(
                        value = gratitudeDraft,
                        onValueChange = {
                            gratitudeDraft = it
                            onDraftChanged(selectedMood, promptIdx, contentDraft, it)
                        },
                        label = { Text("Gratitude note (optional)") },
                        singleLine = true,
                        shape = RoundedCornerShape(YearOsRadius.Md),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("journal_gratitude_input"),
                    )
                    if (validationError != null) {
                        Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                        Text(
                            text = validationError!!,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("journal_validation_error"),
                        )
                    }
                    Spacer(modifier = Modifier.height(YearOsSpacing.Md))
                    YearOsPrimaryButton(
                        text = if (isSavingNew) "Saving..." else "Save entry",
                        enabled = !isSavingNew,
                        onClick = {
                            if (contentDraft.isBlank()) {
                                validationError = "Write a few thoughts before saving."
                            } else {
                                isSavingNew = true
                                validationError = null
                                onSaveEntry(
                                    selectedMood,
                                    prompts[promptIdx],
                                    contentDraft,
                                    gratitudeDraft,
                                    0L,
                                    state.todayIso,
                                    System.currentTimeMillis(),
                                ) { success, error ->
                                    isSavingNew = false
                                    if (success) {
                                        contentDraft = ""
                                        gratitudeDraft = ""
                                        onDraftChanged(selectedMood, promptIdx, "", "")
                                    } else {
                                        validationError = error ?: "Unable to save entry. Draft preserved."
                                    }
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("journal_save_button"),
                    )
                }
            }

            item(key = "entries_header") {
                Column(verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm)) {
                    Text(
                        text = "Past entries (${state.journalEntries.size})",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (state.journalEntries.isNotEmpty()) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search mood, words, or gratitude...") },
                            singleLine = true,
                            shape = RoundedCornerShape(YearOsRadius.Full),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("journal_search_input"),
                        )
                    }
                }
            }

            if (filteredEntries.isEmpty()) {
                item(key = "entries_empty") {
                    YearOsEmptyState(
                        icon = Icons.Rounded.Book,
                        title = if (state.journalEntries.isEmpty()) "Your journal is blank" else "No matching entries",
                        message = "Saved locally on this device.",
                    )
                }
            } else {
                items(items = filteredEntries, key = { it.id }) { entry ->
                    YearOsCard(
                        modifier = Modifier.testTag("journal_entry_card_${entry.id}"),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${CalendarEngine.formatShortMonthDayYear(entry.dateIso)} · ${entry.mood}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f),
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { editingEntry = entry },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("journal_edit_button_${entry.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = "Edit journal entry",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(
                                    onClick = { deleteCandidateId = entry.id },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("journal_delete_button_${entry.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete journal entry",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        if (entry.promptText.isNotBlank()) {
                            Text(
                                text = entry.promptText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.height(YearOsSpacing.Xs))
                        }
                        Text(
                            text = entry.content,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (entry.gratitudeNote.isNotBlank()) {
                            Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                            Text(
                                text = "Grateful for: ${entry.gratitudeNote}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }

    editingEntry?.let { entry ->
        var editMood by remember(entry.id) { mutableStateOf(entry.mood.takeIf { it in moods } ?: "Grounded") }
        var editContent by remember(entry.id) { mutableStateOf(entry.content) }
        var editGratitude by remember(entry.id) { mutableStateOf(entry.gratitudeNote) }
        var editError by remember(entry.id) { mutableStateOf<String?>(null) }
        var isUpdating by remember(entry.id) { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { if (!isUpdating) editingEntry = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = "Edit entry · ${CalendarEngine.formatShortMonthDayYear(entry.dateIso)}",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                        verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                    ) {
                        moods.forEach { mood ->
                            YearOsPillChip(
                                label = mood,
                                selected = editMood == mood,
                                onClick = { editMood = mood },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = editContent,
                        onValueChange = {
                            editContent = it
                            editError = null
                        },
                        label = { Text("Reflection") },
                        minLines = 4,
                        shape = RoundedCornerShape(YearOsRadius.Md),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("journal_edit_content_input"),
                    )
                    OutlinedTextField(
                        value = editGratitude,
                        onValueChange = { editGratitude = it },
                        label = { Text("Gratitude note (optional)") },
                        singleLine = true,
                        shape = RoundedCornerShape(YearOsRadius.Md),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("journal_edit_gratitude_input"),
                    )
                    if (editError != null) {
                        Text(
                            text = editError!!,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isUpdating,
                    onClick = { editingEntry = null },
                ) {
                    Text("Cancel")
                }
            },
            confirmButton = {
                Button(
                    enabled = !isUpdating,
                    onClick = {
                        if (editContent.isBlank()) {
                            editError = "Reflection cannot be blank."
                        } else {
                            isUpdating = true
                            onSaveEntry(
                                editMood,
                                entry.promptText,
                                editContent,
                                editGratitude,
                                entry.id,
                                entry.dateIso,
                                entry.createdAtMillis,
                            ) { success, err ->
                                isUpdating = false
                                if (success) {
                                    editingEntry = null
                                } else {
                                    editError = err ?: "Unable to update entry."
                                }
                            }
                        }
                    },
                    shape = RoundedCornerShape(YearOsRadius.Full),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier.testTag("journal_edit_save_button"),
                ) {
                    Text(if (isUpdating) "Saving..." else "Save changes")
                }
            },
        )
    }

    if (deleteCandidateId != null) {
        YearOsConfirmationDialog(
            title = "Delete journal entry?",
            message = "This removes the entry from your journal. You can briefly undo from the banner.",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                deleteCandidateId?.let(onDeleteEntry)
                deleteCandidateId = null
            },
            onDismiss = { deleteCandidateId = null },
        )
    }
}
