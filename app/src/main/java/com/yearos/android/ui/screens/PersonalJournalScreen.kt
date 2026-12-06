package com.yearos.android.ui.screens

import android.view.WindowManager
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
    onSaveEntry: (mood: String, promptText: String, content: String, gratitudeNote: String) -> Unit,
    onDeleteEntry: (Long) -> Unit,
) {
    val ext = LocalYearOsColors.current
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val lockEnabled = state.preferences.biometricJournalLock
    val requiresLock = lockEnabled && !state.isJournalUnlocked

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
    var searchQuery by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }
    var deleteCandidateId by remember { mutableStateOf<Long?>(null) }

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
                            text = "Unlock with biometrics or device PIN.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (lockError != null) {
                            Text(
                                text = lockError!!,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        YearOsPrimaryButton(
                            text = "Unlock journal",
                            onClick = {
                                if (activity != null && BiometricHelper.isAuthenticationAvailable(context)) {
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
                                } else {
                                    onUnlockJournal()
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("journal_unlock_button"),
                        )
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
                    it.mood.contains(q, ignoreCase = true)
            }
        }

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
            // Mood chips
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
                            onClick = { selectedMood = mood },
                            modifier = Modifier.testTag("journal_mood_${mood.lowercase()}"),
                        )
                    }
                }
            }

            // Guided Prompt Card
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
                        onClick = { promptIdx = (promptIdx + 1) % prompts.size },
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

            // Writing Surface
            YearOsCard {
                OutlinedTextField(
                    value = contentDraft,
                    onValueChange = {
                        contentDraft = it
                        validationError = null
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
                    onValueChange = { gratitudeDraft = it },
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
                    )
                }
                Spacer(modifier = Modifier.height(YearOsSpacing.Md))
                YearOsPrimaryButton(
                    text = "Save entry",
                    onClick = {
                        if (contentDraft.isBlank()) {
                            validationError = "Write a few thoughts before saving."
                        } else {
                            onSaveEntry(selectedMood, prompts[promptIdx], contentDraft, gratitudeDraft)
                            contentDraft = ""
                            gratitudeDraft = ""
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("journal_save_button"),
                )
            }

            // Past Entries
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
                if (filteredEntries.isEmpty()) {
                    YearOsEmptyState(
                        icon = Icons.Rounded.Book,
                        title = if (state.journalEntries.isEmpty()) "Your journal is blank" else "No matching entries",
                        message = "Saved locally on this device.",
                    )
                } else {
                    filteredEntries.forEach { entry ->
                        YearOsCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${CalendarEngine.formatShortMonthDayYear(entry.dateIso)} · ${entry.mood}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                IconButton(
                                    onClick = { deleteCandidateId = entry.id },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete journal entry",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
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
    }

    if (deleteCandidateId != null) {
        YearOsConfirmationDialog(
            title = "Delete journal entry?",
            message = "This permanently removes the entry from your device.",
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
