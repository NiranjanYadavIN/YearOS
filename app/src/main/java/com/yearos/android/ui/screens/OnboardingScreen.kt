package com.yearos.android.ui.screens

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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.yearos.android.domain.CalendarEngine
import com.yearos.android.ui.components.YearOsPillChip
import com.yearos.android.ui.components.YearOsPrimaryButton
import com.yearos.android.ui.components.YearOsThemeToggleButton
import com.yearos.android.ui.theme.LocalYearOsColors
import com.yearos.android.ui.theme.YearOsRadius
import com.yearos.android.ui.theme.YearOsSpacing

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    onToggleTheme: () -> Unit,
    onComplete: (userName: String, priorities: List<String>, firstGoal: String, firstHabit: String) -> Unit,
    onSkip: () -> Unit,
) {
    val ext = LocalYearOsColors.current
    val currentYear = remember { CalendarEngine.currentYear() }

    val availablePriorities = listOf(
        "Health & Endurance",
        "Career Craft",
        "Finance",
        "Creative Writing",
        "Deep Relationships",
        "Personal Growth",
    )

    var userName by rememberSaveable { mutableStateOf("") }
    val selectedPriorities = remember { mutableStateListOf("Health & Endurance", "Career Craft") }
    var firstGoal by rememberSaveable { mutableStateOf("") }
    var firstHabit by rememberSaveable { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = YearOsSpacing.PageMargin, vertical = YearOsSpacing.Md),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Lg),
            ) {
                // Step Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(YearOsRadius.Full),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.testTag("onboarding_quick_setup_pill"),
                    ) {
                        Text(
                            text = "Quick Setup",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = YearOsSpacing.Sm, vertical = 6.dp),
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                    ) {
                        YearOsThemeToggleButton(isDark = ext.isDark, onToggle = onToggleTheme)
                        TextButton(
                            onClick = onSkip,
                            modifier = Modifier.testTag("onboarding_skip_button"),
                        ) {
                            Text(
                                text = "Skip",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                // Editorial Welcome
                Column(verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm)) {
                    Text(
                        text = "YearOS · $currentYear",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "Design your life.\nOwn your year.",
                        style = MaterialTheme.typography.displayLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Private, offline, and tailored to $currentYear.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // Personal Name
                Column(verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs)) {
                    Text(
                        text = "1. What should YearOS call you?",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = userName,
                        onValueChange = { userName = it },
                        placeholder = { Text("Your name (optional)") },
                        singleLine = true,
                        shape = RoundedCornerShape(YearOsRadius.Md),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_name_input"),
                    )
                }

                // Priority Selection (up to 3)
                Column(verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "2. Select up to three $currentYear priorities",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "${selectedPriorities.size}/3",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                        verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                    ) {
                        availablePriorities.forEach { priority ->
                            val isSelected = selectedPriorities.contains(priority)
                            YearOsPillChip(
                                label = priority,
                                selected = isSelected,
                                onClick = {
                                    if (isSelected) {
                                        selectedPriorities.remove(priority)
                                    } else if (selectedPriorities.size < 3) {
                                        selectedPriorities.add(priority)
                                        validationError = null
                                    } else {
                                        validationError = "You can pick up to 3 core focus areas."
                                    }
                                },
                                modifier = Modifier.testTag("onboarding_priority_${priority.lowercase().replace(" ", "_")}"),
                            )
                        }
                    }
                }

                // First Goal & First Habit Quick Setup
                Column(
                    verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Md),
                    modifier = Modifier.padding(top = YearOsSpacing.Sm),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs)) {
                        Text(
                            text = "3. First $currentYear goal (optional)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = firstGoal,
                            onValueChange = { firstGoal = it },
                            placeholder = { Text("e.g., Run a half-marathon") },
                            singleLine = true,
                            shape = RoundedCornerShape(YearOsRadius.Md),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("onboarding_goal_input"),
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs)) {
                        Text(
                            text = "4. One daily habit (optional)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = firstHabit,
                            onValueChange = { firstHabit = it },
                            placeholder = { Text("e.g., Hydrate & 20m morning walk") },
                            singleLine = true,
                            shape = RoundedCornerShape(YearOsRadius.Md),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("onboarding_habit_input"),
                        )
                    }
                }

                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Spacer(modifier = Modifier.height(YearOsSpacing.Md))
            }

            YearOsPrimaryButton(
                text = "Begin $currentYear in YearOS",
                icon = Icons.AutoMirrored.Rounded.ArrowForward,
                useAccentContainer = true,
                onClick = {
                    onComplete(
                        userName,
                        selectedPriorities.toList(),
                        firstGoal,
                        firstHabit,
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_begin_button"),
            )
        }
    }
}
